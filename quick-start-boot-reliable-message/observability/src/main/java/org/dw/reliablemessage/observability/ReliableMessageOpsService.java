package org.dw.reliablemessage.observability;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerParkedRecordQuery;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.autoconfigure.ReliableMessageBusinessExecutor;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.autoconfigure.ReliableMessageProperties;
import org.dw.reliablemessage.core.consumer.ConsumerControlResult;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
import org.springframework.beans.factory.ObjectProvider;

/**
 * reliable-message 1 期运维止血服务。
 */
public class ReliableMessageOpsService {

    private static final String REPLAY_CODE = "reliable-message.parked-replay";

    private final ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider;
    private final ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider;
    private final ObjectProvider<ReliableMessageCompensationService> compensationServiceProvider;
    private final ObjectProvider<ConsumerStateStore> consumerStateStoreProvider;
    private final ObjectProvider<ProducerLogStore> producerLogStoreProvider;
    private final ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final ReliableMessageRecordFactory recordFactory;
    private final ReliableMessageTraceContextBridge traceContextBridge;
    private final ReliableMessageObservationCollector observationCollector;
    private final ReliableMessageProperties properties;
    private final String instanceReplayOwner = "reliable-message-ops-" + UUID.randomUUID();

    public ReliableMessageOpsService(ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider,
                                     ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
                                     ObjectProvider<ReliableMessageCompensationService> compensationServiceProvider,
                                     ObjectProvider<ConsumerStateStore> consumerStateStoreProvider,
                                     ObjectProvider<ProducerLogStore> producerLogStoreProvider,
                                     ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider,
                                     ReliableMessageDigestGenerator digestGenerator,
                                     ReliableMessageRecordFactory recordFactory,
                                     ReliableMessageTraceContextBridge traceContextBridge,
                                     ObjectProvider<ReliableMessageObservationCollector> observationCollectorProvider,
                                     ReliableMessageProperties properties) {
        this.orchestratorProvider = orchestratorProvider;
        this.listenerRegistrarProvider = listenerRegistrarProvider;
        this.compensationServiceProvider = compensationServiceProvider;
        this.consumerStateStoreProvider = consumerStateStoreProvider;
        this.producerLogStoreProvider = producerLogStoreProvider;
        this.businessExecutorProvider = businessExecutorProvider;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP : traceContextBridge;
        this.observationCollector = observationCollectorProvider.getIfAvailable(() -> ReliableMessageObservationCollector.NO_OP);
        this.properties = properties;
    }

    public Map<String, Object> currentState() {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        ReliableMessageBusinessExecutor executor = businessExecutorProvider.getIfAvailable();
        ProducerLogStore producerLogStore = producerLogStoreProvider.getIfAvailable();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("listeners", orchestrator == null ? List.of() : orchestrator.listenerSnapshots());
        result.put("businessExecutor", Map.of(
                "queueSize", executor == null ? 0 : executor.getQueueSize(),
                "activeCount", executor == null ? 0 : executor.getActiveCount(),
                "poolSize", executor == null ? 0 : executor.getPoolSize(),
                "rejectedTotal", executor == null ? 0L : executor.getRejectedCount()
        ));
        result.put("backlog", Map.of(
                "producerProcessing", producerLogStore == null ? 0L : producerLogStore.countProcessingBacklog(),
                "compensation", producerLogStore == null ? 0L : producerLogStore.countCompensationBacklog()
        ));
        return result;
    }

    public Map<String, Object> pauseListener(String listenerId) {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        if (orchestrator == null) {
            return actionResult("unavailable", "consumer-orchestrator-unavailable");
        }
        return controlResult(orchestrator.pauseListener(listenerId));
    }

    public Map<String, Object> resumeListener(String listenerId) {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        if (orchestrator == null) {
            return actionResult("unavailable", "consumer-orchestrator-unavailable");
        }
        return controlResult(orchestrator.resumeListener(listenerId));
    }

    public Map<String, Object> triggerCompensationNow() {
        ReliableMessageCompensationService compensationService = compensationServiceProvider.getIfAvailable();
        if (!properties.getCompensation().isEnabled()) {
            return actionResult("disabled", "compensation-disabled");
        }
        if (compensationService == null) {
            return actionResult("unavailable", "compensation-service-unavailable");
        }
        compensationService.scanAndCompensate();
        return actionResult("ok", "compensation-triggered");
    }

    public Map<String, Object> queryParked(String digest,
                                           String listenerId,
                                           String groupId,
                                           String status,
                                           Integer limit) {
        ConsumerStateStore consumerStateStore = consumerStateStoreProvider.getIfAvailable();
        if (consumerStateStore == null) {
            return actionResult("unavailable", "consumer-state-store-unavailable");
        }
        ConsumerParkedStatus parkedStatus = parseParkedStatus(status);
        List<ConsumerParkedRecord> records = consumerStateStore.findParkedRecords(
                new ConsumerParkedRecordQuery(digest, listenerId, groupId, parkedStatus, limit == null ? 20 : limit)
        );
        return Map.of(
                "status", "ok",
                "items", records.stream().map(this::toParkedView).toList()
        );
    }

    public Map<String, Object> replayParked(String parkedId) {
        ConsumerStateStore consumerStateStore = consumerStateStoreProvider.getIfAvailable();
        ReliableMessageListenerRegistrar listenerRegistrar = listenerRegistrarProvider.getIfAvailable();
        if (consumerStateStore == null || listenerRegistrar == null) {
            return actionResult("unavailable", "consumer-runtime-unavailable");
        }
        Optional<ConsumerParkedRecord> parkedRecordOptional = consumerStateStore.findParkedRecord(parkedId);
        if (parkedRecordOptional.isEmpty()) {
            return actionResult("not_found", "parked-record-not-found");
        }
        ConsumerParkedRecord parkedRecord = parkedRecordOptional.get();
        if (parkedRecord.status() == ConsumerParkedStatus.REPLAYED) {
            return actionResult("conflict", "parked-record-already-replayed");
        }
        boolean acquired = consumerStateStore.tryAcquireParkedReplay(
                parkedId,
                instanceReplayOwner,
                Instant.now(),
                properties.getOps().getReplayLockTimeout()
        );
        if (!acquired) {
            Optional<ConsumerParkedRecord> latest = consumerStateStore.findParkedRecord(parkedId);
            if (latest.isPresent() && latest.get().status() == ConsumerParkedStatus.REPLAYED) {
                return actionResult("conflict", "parked-record-already-replayed");
            }
            return actionResult("conflict", "parked-record-replay-in-progress");
        }

        Instant begin = Instant.now();
        boolean replayed = false;
        try (ParkedReplayLeaseGuard leaseGuard = ParkedReplayLeaseGuard.start(
                consumerStateStore,
                parkedId,
                instanceReplayOwner,
                properties.getOps().getReplayLockTimeout()
        )) {
            RegisteredListener listener = listenerRegistrar.getListenerRegistry().getRequired(parkedRecord.listenerId());
            String claimId = resolveClaimId(parkedRecord, listener);
            if (consumerStateStore.isConsumed(parkedRecord.digest(), parkedRecord.topic(), parkedRecord.groupId())) {
                replayed = consumerStateStore.markParkedRecordReplayed(parkedId, instanceReplayOwner, Instant.now());
                saveReplayWorkRecord(listener, parkedRecord, null, begin, "parked-replay-success");
                return actionResult(replayed ? "ok" : "conflict", replayed ? "parked-record-replayed" : "parked-record-replay-finalize-conflict");
            }

            org.dw.reliablemessage.api.model.ReliableMessage<?> message =
                    digestGenerator.deserialize(parkedRecord.messageJson(), listener.definition().getPayloadType());
            try (ReliableMessageTraceContextBridge.TraceScope ignored = traceContextBridge.openScope(buildReplayTraceContext(parkedRecord))) {
                leaseGuard.assertActive(parkedId);
                listener.invoker().invoke(message);
                leaseGuard.renewAndAssertActive();
                consumerStateStore.markConsumerMessageConsumed(claimId);
                replayed = consumerStateStore.markParkedRecordReplayed(parkedId, instanceReplayOwner, Instant.now());
                if (!replayed) {
                    throw new IllegalStateException("停车记录回放成功后标记 REPLAYED 失败: " + parkedId);
                }
                saveReplayWorkRecord(listener, parkedRecord, message, begin, "parked-replay-success");
                ReliableMessageTraceEventLogger.info("rm.consume.parked_replay",
                        buildReplayFields(listener, parkedRecord, "0", "parked-replay-success"),
                        "停车消息人工回放成功");
                observationCollector.recordParkedReplay(
                        ReliableMessageProviderDetector.detect(parkedRecord.topic(), listener.definition().getSubscriptionType()),
                        parkedRecord.topic(),
                        parkedRecord.type(),
                        parkedRecord.subtype()
                );
                return actionResult("ok", "parked-record-replayed");
            }
        } catch (Exception exception) {
            consumerStateStore.releaseParkedReplay(parkedId, instanceReplayOwner);
            parkedRecordOptional.ifPresent(record -> {
                RegisteredListener listener = safeResolveListener(listenerRegistrar, record.listenerId());
                saveReplayWorkRecord(listener, record, null, begin, "parked-replay-fail");
                ReliableMessageTraceEventLogger.error("rm.consume.parked_replay_fail",
                        buildReplayFields(listener, record, REPLAY_CODE, "parked-replay-fail"),
                        "停车消息人工回放失败",
                        exception);
                observationCollector.recordParkedReplayFail(
                        ReliableMessageProviderDetector.detect(record.topic(), listener == null ? "" : listener.definition().getSubscriptionType()),
                        record.topic(),
                        record.type(),
                        record.subtype()
                );
            });
            return Map.of(
                    "status", "fail",
                    "message", "parked-record-replay-failed",
                    "error", exception.getMessage()
            );
        }
    }

    private RegisteredListener safeResolveListener(ReliableMessageListenerRegistrar registrar, String listenerId) {
        try {
            return registrar.getListenerRegistry().getRequired(listenerId);
        } catch (Exception exception) {
            return null;
        }
    }

    private String resolveClaimId(ConsumerParkedRecord parkedRecord, RegisteredListener listener) {
        if (parkedRecord.claimId() != null && !parkedRecord.claimId().isBlank()) {
            return parkedRecord.claimId();
        }
        return recordFactory.buildRawConsumerMessageRecord(
                parkedRecord.digest(),
                parkedRecord.messageId(),
                parkedRecord.topic(),
                parkedRecord.partition(),
                parkedRecord.groupId(),
                parkedRecord.offset(),
                parkedRecord.messageKey()
        ).id();
    }

    private void saveReplayWorkRecord(RegisteredListener listener,
                                      ConsumerParkedRecord parkedRecord,
                                      org.dw.reliablemessage.api.model.ReliableMessage<?> message,
                                      Instant begin,
                                      String result) {
        try {
            if (listener == null || message == null) {
                consumerStateStoreProvider.getIfAvailable().saveConsumerWorkRecord(
                        recordFactory.buildRawConsumerWorkRecord(
                                parkedRecord.topic(),
                                parkedRecord.partition(),
                                parkedRecord.groupId(),
                                parkedRecord.offset(),
                                begin,
                                (int) java.time.Duration.between(begin, Instant.now()).toMillis(),
                                REPLAY_CODE,
                                result,
                                parkedRecord.messageJson()
                        )
                );
                return;
            }
            consumerStateStoreProvider.getIfAvailable().saveConsumerWorkRecord(
                    recordFactory.buildConsumerWorkRecord(
                            message,
                            parkedRecord.topic(),
                            parkedRecord.partition(),
                            parkedRecord.groupId(),
                            parkedRecord.offset(),
                            begin,
                            (int) java.time.Duration.between(begin, Instant.now()).toMillis(),
                            REPLAY_CODE,
                            result
                    )
            );
        } catch (Exception ignored) {
        }
    }

    private Map<String, String> buildReplayTraceContext(ConsumerParkedRecord parkedRecord) {
        Map<String, String> traceContext = new LinkedHashMap<>();
        if (parkedRecord.traceParent() != null && !parkedRecord.traceParent().isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_PARENT, parkedRecord.traceParent());
        }
        if (parkedRecord.traceState() != null && !parkedRecord.traceState().isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_STATE, parkedRecord.traceState());
        }
        return traceContext;
    }

    private Map<String, String> buildReplayFields(RegisteredListener listener,
                                                  ConsumerParkedRecord parkedRecord,
                                                  String code,
                                                  String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER,
                ReliableMessageProviderDetector.detect(parkedRecord.topic(), listener == null ? "" : listener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, parkedRecord.topic());
        fields.put(ReliableMessageTraceLogKeys.GROUP, parkedRecord.groupId());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, parkedRecord.listenerId());
        if (parkedRecord.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(parkedRecord.partition()));
        }
        if (parkedRecord.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(parkedRecord.offset()));
        }
        if (parkedRecord.digest() != null && !parkedRecord.digest().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.DIGEST, parkedRecord.digest());
        }
        if (parkedRecord.messageKey() != null && !parkedRecord.messageKey().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, parkedRecord.messageKey());
        }
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        return fields;
    }

    private ConsumerParkedStatus parseParkedStatus(String status) {
        if (status == null || status.isBlank()) {
            return ConsumerParkedStatus.PARKED;
        }
        return ConsumerParkedStatus.valueOf(status.trim().toUpperCase());
    }

    private ParkedRecordView toParkedView(ConsumerParkedRecord record) {
        return new ParkedRecordView(
                record.id(),
                record.digest(),
                record.listenerId(),
                record.groupId(),
                record.code(),
                record.status().name(),
                record.createdAt(),
                record.replayedAt()
        );
    }

    private Map<String, Object> actionResult(String status, String message) {
        return Map.of("status", status, "message", message);
    }

    private Map<String, Object> controlResult(ConsumerControlResult result) {
        String status = switch (result.status()) {
            case OK -> "ok";
            case NOT_FOUND -> "not_found";
            case UNSUPPORTED -> "unsupported";
        };
        return actionResult(status, result.message());
    }

    /**
     * 长时间人工回放期间持续刷新租约，避免其他实例把仍在执行的 replay 误判成超时并再次接管。
     */
    private static final class ParkedReplayLeaseGuard implements AutoCloseable {

        private final ScheduledExecutorService scheduler;
        private final ScheduledFuture<?> renewFuture;
        private final AtomicBoolean lost;
        private final ConsumerStateStore consumerStateStore;
        private final String parkedId;
        private final String replayOwner;
        private final boolean renewalEnabled;

        private ParkedReplayLeaseGuard(ScheduledExecutorService scheduler,
                                       ScheduledFuture<?> renewFuture,
                                       AtomicBoolean lost,
                                       ConsumerStateStore consumerStateStore,
                                       String parkedId,
                                       String replayOwner,
                                       boolean renewalEnabled) {
            this.scheduler = scheduler;
            this.renewFuture = renewFuture;
            this.lost = lost;
            this.consumerStateStore = consumerStateStore;
            this.parkedId = parkedId;
            this.replayOwner = replayOwner;
            this.renewalEnabled = renewalEnabled;
        }

        private static ParkedReplayLeaseGuard start(ConsumerStateStore consumerStateStore,
                                                    String parkedId,
                                                    String replayOwner,
                                                    Duration replayLockTimeout) {
            if (replayLockTimeout == null || replayLockTimeout.isZero() || replayLockTimeout.isNegative()) {
                return new ParkedReplayLeaseGuard(null, null, new AtomicBoolean(false),
                        consumerStateStore, parkedId, replayOwner, false);
            }
            long renewIntervalMillis = Math.max(10L, Math.min(replayLockTimeout.toMillis() / 3L, 30_000L));
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "reliable-message-parked-replay-renew");
                thread.setDaemon(true);
                return thread;
            });
            AtomicBoolean lost = new AtomicBoolean(false);
            ScheduledFuture<?> renewFuture = scheduler.scheduleWithFixedDelay(() -> {
                try {
                    boolean renewed = consumerStateStore.renewParkedReplay(parkedId, replayOwner, Instant.now());
                    if (!renewed) {
                        lost.set(true);
                    }
                } catch (Exception exception) {
                    lost.set(true);
                    ReliableMessageTraceEventLogger.warn("rm.consume.parked_replay_lease_renew_retry",
                            Map.of(
                                    ReliableMessageTraceLogKeys.CODE, REPLAY_CODE,
                                    ReliableMessageTraceLogKeys.RESULT, "parked-replay-lease-renew-retry"
                            ),
                            "停车消息回放租约续租失败，当前实例将保守终止本次回放确认");
                }
            }, renewIntervalMillis, renewIntervalMillis, TimeUnit.MILLISECONDS);
            return new ParkedReplayLeaseGuard(scheduler, renewFuture, lost,
                    consumerStateStore, parkedId, replayOwner, true);
        }

        private void assertActive(String parkedId) {
            if (lost.get()) {
                throw new IllegalStateException("停车消息人工回放租约已失效，当前实例不再确认本次回放结果: " + parkedId);
            }
        }

        /**
         * 最终落 replay 结果前同步续租一次，避免后台续租线程与业务线程之间的可见性竞态。
         */
        private void renewAndAssertActive() {
            assertActive(parkedId);
            if (!renewalEnabled) {
                return;
            }
            try {
                boolean renewed = consumerStateStore.renewParkedReplay(parkedId, replayOwner, Instant.now());
                if (!renewed) {
                    lost.set(true);
                }
            } catch (Exception exception) {
                lost.set(true);
                throw new IllegalStateException("停车消息人工回放租约续租失败，当前实例不再确认本次回放结果: " + parkedId,
                        exception);
            }
            assertActive(parkedId);
        }

        @Override
        public void close() {
            if (renewFuture != null) {
                renewFuture.cancel(true);
            }
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }
    }

    public record ParkedRecordView(
            String parkedId,
            String digest,
            String listenerId,
            String groupId,
            String code,
            String status,
            Instant createdAt,
            Instant replayedAt
    ) {
    }
}
