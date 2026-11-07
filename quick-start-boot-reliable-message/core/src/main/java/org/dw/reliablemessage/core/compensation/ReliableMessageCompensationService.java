package org.dw.reliablemessage.core.compensation;

import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageCompensationObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageAsyncOperations;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;

/**
 * 补偿服务。
 */
public class ReliableMessageCompensationService {

    private final ProducerLogStore producerLogStore;

    private final DistributedExecutionLock executionLock;

    private final ReliableMessageDispatcher dispatcher;

    private final ReliableMessageRecordFactory recordFactory;

    private final String lockName;

    private final Duration readyResendDelay;

    private final Duration deadAfter;

    private final int maxRetryTimes;

    private final int batchSize;

    private final Duration waitTimeout;

    private final Duration leaseTimeout;

    private final ReliableMessageObservationCollector observationCollector;

    private final ReliableMessageTraceContextBridge traceContextBridge;

    private final Clock clock;

    public ReliableMessageCompensationService(ProducerLogStore producerLogStore, DistributedExecutionLock executionLock,
            ReliableMessageDispatcher dispatcher, ReliableMessageRecordFactory recordFactory, String lockName,
            Duration readyResendDelay, Duration deadAfter, int maxRetryTimes, int batchSize, Duration waitTimeout,
            Duration leaseTimeout, ReliableMessageObservationCollector observationCollector,
            ReliableMessageTraceContextBridge traceContextBridge) {
        this(producerLogStore, executionLock, dispatcher, recordFactory, lockName, readyResendDelay, deadAfter,
                maxRetryTimes, batchSize, waitTimeout, leaseTimeout, observationCollector, traceContextBridge,
                Clock.systemUTC());
    }

    ReliableMessageCompensationService(ProducerLogStore producerLogStore, DistributedExecutionLock executionLock,
            ReliableMessageDispatcher dispatcher, ReliableMessageRecordFactory recordFactory, String lockName,
            Duration readyResendDelay, Duration deadAfter, int maxRetryTimes, int batchSize, Duration waitTimeout,
            Duration leaseTimeout, ReliableMessageObservationCollector observationCollector,
            ReliableMessageTraceContextBridge traceContextBridge, Clock clock) {
        this.producerLogStore = producerLogStore;
        this.executionLock = executionLock;
        this.dispatcher = dispatcher;
        this.recordFactory = recordFactory;
        this.lockName = lockName;
        this.readyResendDelay = readyResendDelay;
        this.deadAfter = deadAfter;
        this.maxRetryTimes = maxRetryTimes;
        this.batchSize = batchSize;
        this.waitTimeout = waitTimeout;
        this.leaseTimeout = leaseTimeout;
        this.observationCollector = observationCollector == null ? ReliableMessageObservationCollector.NO_OP
                : observationCollector;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP
                : traceContextBridge;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public void scanAndCompensate() {
        ReliableMessageObservationHandle observationHandle = observationCollector.startCompensation(
                new ReliableMessageCompensationObservationContext("scan", "unknown", "", "", "", "", ""));
        try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
            boolean locked = executionLock.tryLock(lockName, waitTimeout.toMillis(), leaseTimeout.toMillis());
            if (!locked) {
                observationHandle.stop("skipped", "lock-not-acquired", null);
                return;
            }
            try (CompensationScanLeaseGuard leaseGuard = CompensationScanLeaseGuard.start(executionLock, lockName,
                    leaseTimeout)) {
                List<ProcessingMessageRecord> candidates = producerLogStore.findCompensationCandidates(batchSize);
                observationCollector.recordCompensationScan(resolveProvider(candidates), candidates.size());
                ReliableMessageTraceEventLogger.info("rm.compensation.scan",
                        Map.of(ReliableMessageTraceLogKeys.PROVIDER, resolveProvider(candidates),
                                ReliableMessageTraceLogKeys.RESULT, "candidateCount=" + candidates.size(),
                                ReliableMessageTraceLogKeys.CODE, "0"),
                        "可靠消息补偿扫描完成");
                for (ProcessingMessageRecord candidate : candidates) {
                    leaseGuard.assertActive();
                    handle(candidate);
                }
                leaseGuard.assertActive();
                observationHandle.stop("success", "0", null);
            }
            catch (Exception exception) {
                observationHandle.stop("fail", "reliable-message.compensation.scan", exception);
                throw exception;
            }
            finally {
                executionLock.unlock(lockName);
            }
        }
    }

    private void handle(ProcessingMessageRecord record) {
        if (recoverTerminalRecord(record)) {
            return;
        }
        // 首发或重发刚进入发送态时，不能让补偿线程提前接管；超过宽限窗口则按异常中断恢复。
        if (shouldSkipDispatchingRecord(record)) {
            return;
        }
        if (shouldMarkDead(record)) {
            moveToDead(record);
            return;
        }
        if (!shouldRetry(record)) {
            return;
        }
        retry(record);
    }

    private boolean recoverTerminalRecord(ProcessingMessageRecord record) {
        if (!ProcessingMessageRecord.STATE_TERMINAL.equals(record.state())) {
            return false;
        }
        if (record.status() == ReliableMessageStatus.NORMAL) {
            producerLogStore.saveArchivedRecord(recordFactory.buildArchivedRecord(record));
        }
        else if (record.status() == ReliableMessageStatus.DEAD) {
            producerLogStore.saveDeadRecord(recordFactory.buildDeadRecord(record));
        }
        else {
            return false;
        }
        producerLogStore.deleteProcessingRecord(record.id());
        return true;
    }

    private void retry(ProcessingMessageRecord record) {
        ProcessingMessageRecord retryRecord = record
            .withRetryStatus(record.retryTimes() == null ? 1 : record.retryTimes() + 1);
        if (!producerLogStore.tryUpdateProcessingRecord(record, retryRecord)) {
            return;
        }
        try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge
            .openScope(buildTraceContext(retryRecord))) {
            ReliableMessageObservationHandle observationHandle = observationCollector
                .startCompensation(buildCompensationContext("retry", retryRecord));
            ReliableMessageTraceEventLogger.info("rm.compensation.retry",
                    buildCompensationFields(retryRecord, "0", "retry"), "可靠消息进入补偿重试");
            try {
                dispatcher.resend(retryRecord).thenAccept(result -> {
                    try (ReliableMessageTraceContextBridge.TraceScope callbackTraceScope = traceContextBridge
                        .openScope(buildTraceContext(retryRecord));
                            ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                        handleResendResult(retryRecord, result);
                        observationHandle.stop(result.success() ? "success" : "fail",
                                result.success() ? "0" : result.code(),
                                result.success() ? null : new IllegalStateException(result.message()));
                    }
                });
            }
            catch (Exception exception) {
                try (ReliableMessageTraceContextBridge.TraceScope callbackTraceScope = traceContextBridge
                    .openScope(buildTraceContext(retryRecord));
                        ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    producerLogStore.findProcessingRecord(retryRecord.id())
                        .ifPresent(existing -> producerLogStore.updateProcessingRecord(existing.markFailed()));
                    observationHandle.stop("fail", "reliable-message.compensation.retry", exception);
                }
                throw exception;
            }
        }
    }

    private void handleResendResult(ProcessingMessageRecord record, ReliableMessageSendResult sendResult) {
        if (!sendResult.success()) {
            producerLogStore.findProcessingRecord(record.id())
                .ifPresent(existing -> producerLogStore.updateProcessingRecord(existing.markFailed()));
        }
    }

    private boolean shouldSkipDispatchingRecord(ProcessingMessageRecord record) {
        if (!record.isDispatching()) {
            return false;
        }
        return Duration.between(record.updatedAt(), clock.instant()).compareTo(resolveReadyResendDelay(record)) <= 0;
    }

    private boolean shouldRetry(ProcessingMessageRecord record) {
        if (record.status() == ReliableMessageStatus.FAIL || record.status() == ReliableMessageStatus.COMPENSATE) {
            return true;
        }
        if (record.status() == ReliableMessageStatus.READY) {
            return Duration.between(record.createdAt(), clock.instant())
                .compareTo(resolveReadyResendDelay(record)) >= 0;
        }
        return false;
    }

    private boolean shouldMarkDead(ProcessingMessageRecord record) {
        Duration age = Duration.between(record.createdAt(), clock.instant());
        if (record.status() == ReliableMessageStatus.READY) {
            return age.compareTo(resolveDeadAfter(record)) >= 0;
        }
        if (record.status() == ReliableMessageStatus.FAIL || record.status() == ReliableMessageStatus.COMPENSATE) {
            int retryTimes = record.retryTimes() == null ? 0 : record.retryTimes();
            return retryTimes >= resolveMaxRetryTimes(record) || age.compareTo(resolveDeadAfter(record)) >= 0;
        }
        return record.status() == ReliableMessageStatus.DEAD;
    }

    private Duration resolveReadyResendDelay(ProcessingMessageRecord record) {
        return record.readyResendDelay() == null ? readyResendDelay : record.readyResendDelay();
    }

    private Duration resolveDeadAfter(ProcessingMessageRecord record) {
        return record.deadAfter() == null ? deadAfter : record.deadAfter();
    }

    private int resolveMaxRetryTimes(ProcessingMessageRecord record) {
        return record.maxRetryTimes() == null ? maxRetryTimes : record.maxRetryTimes();
    }

    private void moveToDead(ProcessingMessageRecord record) {
        ProcessingMessageRecord deadRecord = record.markDead();
        if (!producerLogStore.tryUpdateProcessingRecord(record, deadRecord)) {
            return;
        }
        producerLogStore.saveDeadRecord(recordFactory.buildDeadRecord(deadRecord));
        producerLogStore.deleteProcessingRecord(deadRecord.id());
        ReliableMessageTraceEventLogger.warn("rm.compensation.dead", buildCompensationFields(deadRecord, "0", "dead"),
                "可靠消息进入死信");
        observationCollector.recordDeadLetter(ReliableMessageProviderDetector.detect(deadRecord.topic(), ""),
                deadRecord.topic(), deadRecord.type(), deadRecord.subtype());
    }

    private ReliableMessageCompensationObservationContext buildCompensationContext(String action,
            ProcessingMessageRecord record) {
        return new ReliableMessageCompensationObservationContext(action,
                ReliableMessageProviderDetector.detect(record.topic(), ""), record.topic(), record.type(),
                record.subtype(), record.id(), record.messageKey());
    }

    private Map<String, String> buildCompensationFields(ProcessingMessageRecord record, String code, String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(record.topic(), ""));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, record.topic());
        fields.put(ReliableMessageTraceLogKeys.TYPE, record.type());
        fields.put(ReliableMessageTraceLogKeys.SUBTYPE, record.subtype());
        fields.put(ReliableMessageTraceLogKeys.DIGEST, record.id());
        fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, record.messageKey());
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        if (record.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(record.partition()));
        }
        if (record.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(record.offset()));
        }
        return fields;
    }

    private Map<String, String> buildTraceContext(ProcessingMessageRecord record) {
        Map<String, String> traceContext = new LinkedHashMap<>();
        if (record.traceParent() != null && !record.traceParent().isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_PARENT, record.traceParent());
        }
        if (record.traceState() != null && !record.traceState().isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_STATE, record.traceState());
        }
        return traceContext;
    }

    private String resolveProvider(List<ProcessingMessageRecord> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return "unknown";
        }
        return ReliableMessageProviderDetector.detect(candidates.get(0).topic(), "");
    }

    /**
     * 补偿扫描是“拿到分布式锁后整批遍历候选”的模型。 如果扫描时间超过租约，而锁又没有续租，就会出现两个实例同时基于不同批次快照推进补偿。
     * 这里在扫描期间持续续租；一旦续租失败，则保守地中断本轮扫描，避免继续处理陈旧快照。
     */
    private static final class CompensationScanLeaseGuard implements AutoCloseable {

        private final ScheduledExecutorService scheduler;

        private final AtomicReference<CompletableFuture<?>> renewFutureRef;

        private final AtomicBoolean lost;

        private final AtomicBoolean closed;

        private CompensationScanLeaseGuard(ScheduledExecutorService scheduler,
                AtomicReference<CompletableFuture<?>> renewFutureRef, AtomicBoolean lost, AtomicBoolean closed) {
            this.scheduler = scheduler;
            this.renewFutureRef = renewFutureRef;
            this.lost = lost;
            this.closed = closed;
        }

        private static CompensationScanLeaseGuard start(DistributedExecutionLock executionLock, String lockName,
                Duration leaseTimeout) {
            if (leaseTimeout == null || leaseTimeout.isZero() || leaseTimeout.isNegative()) {
                return new CompensationScanLeaseGuard(null, new AtomicReference<>(), new AtomicBoolean(false),
                        new AtomicBoolean(false));
            }
            long renewIntervalMillis = Math.max(10L, Math.min(leaseTimeout.toMillis() / 3L, 30_000L));
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "reliable-message-compensation-lock-renew");
                thread.setDaemon(true);
                return thread;
            });
            AtomicBoolean lost = new AtomicBoolean(false);
            CompensationScanLeaseGuard leaseGuard = new CompensationScanLeaseGuard(scheduler, new AtomicReference<>(),
                    lost, new AtomicBoolean(false));
            leaseGuard.scheduleRenew(() -> {
                try {
                    boolean renewed = executionLock.renewLock(lockName, leaseTimeout.toMillis());
                    if (!renewed) {
                        lost.set(true);
                    }
                }
                catch (Exception exception) {
                    lost.set(true);
                    ReliableMessageTraceEventLogger.error("rm.compensation.lock_renew_fail",
                            Map.of(ReliableMessageTraceLogKeys.CODE, "reliable-message.compensation.lock-renew",
                                    ReliableMessageTraceLogKeys.RESULT, "lock-renew-fail"),
                            "可靠消息补偿扫描续租失败，本轮扫描将保守中止", exception);
                }
            }, renewIntervalMillis);
            return leaseGuard;
        }

        private void scheduleRenew(Runnable renewAction, long renewIntervalMillis) {
            if (lost.get() || closed.get() || scheduler == null || scheduler.isShutdown()) {
                return;
            }
            // 补偿续租需要继承启动扫描时的业务上下文，后续递归调度也在恢复后的上下文内重新捕获。
            CompletableFuture<Void> renewFuture = ReliableMessageAsyncOperations.runDelayed(renewIntervalMillis,
                    TimeUnit.MILLISECONDS, scheduler, () -> {
                        if (lost.get() || closed.get()) {
                            return;
                        }
                        renewAction.run();
                        if (!lost.get() && !closed.get()) {
                            scheduleRenew(renewAction, renewIntervalMillis);
                        }
                    });
            renewFutureRef.set(renewFuture);
        }

        private void assertActive() {
            if (lost.get()) {
                throw new IllegalStateException("可靠消息补偿扫描锁租约已失效，本轮扫描停止继续处理候选记录");
            }
        }

        @Override
        public void close() {
            closed.set(true);
            Optional.ofNullable(renewFutureRef.get()).ifPresent(future -> future.cancel(true));
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }

    }

}
