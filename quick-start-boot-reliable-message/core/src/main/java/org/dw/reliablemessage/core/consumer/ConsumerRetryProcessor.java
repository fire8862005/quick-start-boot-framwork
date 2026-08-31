package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;

/**
 * 应用侧 retry 处理器，集中负责到期扫描、业务重放、耗尽后的 block/park 终态迁移。
 */
final class ConsumerRetryProcessor {

    private final ConsumerClaimStore consumerClaimStore;

    private final ConsumerRetryStore consumerRetryStore;

    private final ConsumerParkedStore consumerParkedStore;

    private final ConsumerBlockStore consumerBlockStore;

    private final ReliableMessageDigestGenerator digestGenerator;

    private final ReliableMessageRecordFactory recordFactory;

    private final BusinessMessageInvoker businessMessageInvoker;

    private final ConsumerFailureDecisionEngine failureDecisionEngine;

    private final Duration defaultTimeout;

    private final int batchSize;

    private final Map<String, RegisteredListener> listenersById;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "reliable-message-consumer-retry");
        thread.setDaemon(true);
        return thread;
    });

    private ScheduledFuture<?> retryFuture;

    ConsumerRetryProcessor(ConsumerClaimStore consumerClaimStore, ConsumerRetryStore consumerRetryStore,
            ConsumerParkedStore consumerParkedStore, ConsumerBlockStore consumerBlockStore,
            ReliableMessageDigestGenerator digestGenerator, ReliableMessageRecordFactory recordFactory,
            BusinessMessageInvoker businessMessageInvoker, ConsumerFailureDecisionEngine failureDecisionEngine,
            Duration defaultTimeout, int batchSize, Map<String, RegisteredListener> listenersById) {
        this.consumerClaimStore = consumerClaimStore;
        this.consumerRetryStore = consumerRetryStore;
        this.consumerParkedStore = consumerParkedStore;
        this.consumerBlockStore = consumerBlockStore;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.businessMessageInvoker = businessMessageInvoker;
        this.failureDecisionEngine = failureDecisionEngine;
        this.defaultTimeout = defaultTimeout;
        this.batchSize = batchSize <= 0 ? 1 : batchSize;
        this.listenersById = listenersById;
    }

    synchronized void start(long pollTimeoutMillis) {
        if (retryFuture != null && !retryFuture.isDone()) {
            return;
        }
        retryFuture = scheduler.scheduleWithFixedDelay(this::processDueConsumerRetries, 1L,
                Math.max(1L, pollTimeoutMillis), TimeUnit.MILLISECONDS);
    }

    synchronized void stop() {
        if (retryFuture != null) {
            retryFuture.cancel(true);
            retryFuture = null;
        }
    }

    void processDueConsumerRetries() {
        List<ConsumerRetryRecord> dueRecords;
        try {
            dueRecords = consumerRetryStore.findDueConsumerRetryRecords(Instant.now(), batchSize);
        }
        catch (Exception exception) {
            return;
        }
        for (ConsumerRetryRecord retryRecord : dueRecords) {
            processConsumerRetry(retryRecord);
        }
    }

    void processConsumerRetry(ConsumerRetryRecord retryRecord) {
        RegisteredListener registeredListener = listenersById.get(retryRecord.listenerId());
        if (registeredListener == null) {
            Instant orphanedAt = Instant.now();
            consumerRetryStore.markConsumerRetryOrphaned(retryRecord.id(), "listener-not-found", orphanedAt);
            ReliableMessageTraceEventLogger.warn("rm.consume.retry_orphaned",
                    Map.of(ReliableMessageTraceLogKeys.LISTENER_ID,
                            ConsumerTraceFields.safeString(retryRecord.listenerId()), ReliableMessageTraceLogKeys.TOPIC,
                            ConsumerTraceFields.safeString(retryRecord.topic()), ReliableMessageTraceLogKeys.GROUP,
                            ConsumerTraceFields.safeString(retryRecord.groupId()), ReliableMessageTraceLogKeys.CODE,
                            "reliable-message.retry.orphaned", ReliableMessageTraceLogKeys.RESULT,
                            "listener-not-found"),
                    "应用侧重试任务找不到 listener，已隔离为 ORPHANED");
            return;
        }
        String retryOwner = buildConsumerRetryOwner(retryRecord);
        if (!consumerRetryStore.tryAcquireConsumerRetry(retryRecord.id(), retryOwner, Instant.now(),
                resolveClaimTimeout(registeredListener))) {
            return;
        }
        LeaseGuard retryLeaseGuard = LeaseGuard.start(
                () -> consumerRetryStore.renewConsumerRetry(retryRecord.id(), retryOwner, Instant.now()),
                resolveClaimTimeout(registeredListener), "reliable-message-consumer-retry-renew",
                "应用侧 retry owner 已失效，当前处理线程停止提交结果");
        try (retryLeaseGuard) {
            if (!consumerClaimStore.isConsumerMessageRetryWaiting(retryRecord.claimId())) {
                retryLeaseGuard.assertActive();
                consumerRetryStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, Instant.now());
                if (consumerClaimStore.isConsumerMessageRetryExhausted(retryRecord.claimId())) {
                    consumerBlockStore.markConsumerBlockRetryExhausted(
                            buildConsumerBlockRecordId(retryRecord.claimId()), Instant.now());
                }
                else {
                    releaseConsumerBlock(registeredListener, retryRecord, "claim-already-resolved");
                }
                return;
            }
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = digestGenerator
                .deserialize(retryRecord.payload(), registeredListener.definition().getPayloadType());
            businessMessageInvoker.invoke(registeredListener, decodedMessage);
            retryLeaseGuard.assertActive();
            Instant completedAt = Instant.now();
            if (consumerClaimStore.markConsumerMessageConsumedAfterRetry(retryRecord.claimId(), completedAt)) {
                retryLeaseGuard.assertActive();
                consumerRetryStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, completedAt);
                releaseConsumerBlock(registeredListener, retryRecord, "retry-consumed");
            }
            else {
                consumerRetryStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
            }
        }
        catch (LeaseLostException exception) {
            releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
        }
        catch (Exception exception) {
            if (!retryLeaseGuard.isActive()) {
                releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
                return;
            }
            try {
                handleConsumerRetryFailure(registeredListener, retryRecord, retryOwner, retryLeaseGuard, exception);
            }
            catch (LeaseLostException leaseLostException) {
                releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
            }
        }
    }

    private void handleConsumerRetryFailure(RegisteredListener registeredListener, ConsumerRetryRecord retryRecord,
            String retryOwner, LeaseGuard retryLeaseGuard, Exception exception) {
        ConsumerFailureDecision failureDecision = failureDecisionEngine.decide(resolveFailurePolicy(registeredListener),
                registeredListener.definition().getRetryOptions(), retryRecord.attempt());
        if (failureDecision.action() == ConsumerFailureDecision.Action.SCHEDULE_RETRY) {
            Instant now = Instant.now();
            retryLeaseGuard.assertActive();
            consumerRetryStore.rescheduleConsumerRetryRecord(new ConsumerRetryRecord(retryRecord.id(),
                    retryRecord.claimId(), retryRecord.listenerId(), retryRecord.topic(), retryRecord.partition(),
                    retryRecord.groupId(), retryRecord.offset(), retryRecord.messageKey(), retryRecord.digest(),
                    retryRecord.messageId(), retryRecord.payload(), retryRecord.headers(),
                    failureDecision.nextAttempt(), retryRecord.maxAttempts(), now.plus(failureDecision.nextBackoff()),
                    RecordProcessResult.HANDLE_FAIL.code(), ConsumerTraceFields.describeFailure(exception),
                    ConsumerRetryState.WAITING, "", null, retryRecord.createdAt(), now), retryOwner);
            return;
        }
        if (failureDecision.action() == ConsumerFailureDecision.Action.PARK_AND_ADVANCE) {
            parkRetryExhaustedRecord(registeredListener, retryRecord, retryOwner, retryLeaseGuard, exception);
            return;
        }
        Instant failedAt = Instant.now();
        retryLeaseGuard.assertActive();
        if (consumerClaimStore.markConsumerMessageFailedAfterRetry(retryRecord.claimId(), failedAt)) {
            retryLeaseGuard.assertActive();
            consumerRetryStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, failedAt);
            retryLeaseGuard.assertActive();
            consumerBlockStore.markConsumerBlockRetryExhausted(buildConsumerBlockRecordId(retryRecord.claimId()),
                    failedAt);
        }
        else {
            consumerRetryStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
        }
    }

    private void parkRetryExhaustedRecord(RegisteredListener registeredListener, ConsumerRetryRecord retryRecord,
            String retryOwner, LeaseGuard retryLeaseGuard, Exception exception) {
        TransportMessageRecord record = toTransportMessageRecord(retryRecord);
        ConsumerMessageRecord parkedClaimRecord = new ConsumerMessageRecord(retryRecord.claimId(), retryRecord.digest(),
                retryRecord.messageId(), retryRecord.topic(), retryRecord.partition(), retryRecord.groupId(),
                retryRecord.offset(), retryRecord.messageKey(), retryRecord.createdAt(),
                org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED.name(), Instant.now());
        ConsumerParkedRecord parkedRecord = buildParkedRecord(registeredListener, record, null, parkedClaimRecord,
                RecordProcessResult.HANDLE_FAIL.code(), ConsumerTraceFields.describeFailure(exception));
        retryLeaseGuard.assertActive();
        consumerParkedStore.saveConsumerParkedRecord(parkedRecord);
        Instant parkedAt = Instant.now();
        try {
            retryLeaseGuard.assertActive();
            if (consumerClaimStore.parkConsumerMessageRecordAfterRetry(retryRecord.claimId(), parkedClaimRecord,
                    parkedAt)) {
                retryLeaseGuard.assertActive();
                consumerRetryStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, parkedAt);
                retryLeaseGuard.assertActive();
                releaseConsumerBlock(registeredListener, retryRecord, "retry-parked");
            }
            else {
                rollbackParkedRecord(registeredListener, parkedRecord);
                consumerRetryStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
            }
        }
        catch (LeaseLostException exceptionWhileParking) {
            rollbackParkedRecord(registeredListener, parkedRecord);
            throw exceptionWhileParking;
        }
    }

    private void releaseConsumerRetry(RegisteredListener registeredListener, ConsumerRetryRecord retryRecord,
            String retryOwner, String reason) {
        try {
            consumerRetryStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
        }
        catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.consume.retry_release_fail", ConsumerTraceFields
                .retry(registeredListener, retryRecord, "reliable-message.retry-release", reason),
                    "应用侧 retry owner 释放失败，需要等待租约过期后再次扫描", exception);
        }
    }

    private void releaseConsumerBlock(RegisteredListener registeredListener, ConsumerRetryRecord retryRecord,
            String reason) {
        try {
            consumerBlockStore.deleteConsumerBlockRecord(buildConsumerBlockRecordId(retryRecord.claimId()));
        }
        catch (Exception exception) {
            ReliableMessageTraceEventLogger.error(
                    "rm.consume.retry_block_release_fail", ConsumerTraceFields.retry(registeredListener, retryRecord,
                            "reliable-message.retry-block-release", reason),
                    "应用侧 retry 已进入终态，但持久化阻断记录删除失败，需要人工关注", exception);
        }
    }

    private TransportMessageRecord toTransportMessageRecord(ConsumerRetryRecord retryRecord) {
        return new TransportMessageRecord(retryRecord.topic(),
                retryRecord.partition() == null ? 0 : retryRecord.partition(), retryRecord.offset(), null,
                retryRecord.payload(), retryRecord.headers());
    }

    private ConsumerParkedRecord buildParkedRecord(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, ConsumerMessageRecord parkedClaimRecord,
            String code, String result) {
        String traceParent = ConsumerTraceFields.traceAttribute(record,
                org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys.TRACE_PARENT);
        String traceState = ConsumerTraceFields.traceAttribute(record,
                org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys.TRACE_STATE);
        if (decodedMessage != null) {
            return recordFactory.buildConsumerParkedRecord(decodedMessage, parkedClaimRecord.id(), record.topic(),
                    record.partition(), registeredListener.definition().getGroup(), record.offset(),
                    registeredListener.definition().getId(), code, result, traceParent, traceState);
        }
        org.dw.reliablemessage.api.model.ReliableMessage<?> rawMessage = tryDeserializeRawMessage(record.payload());
        if (rawMessage != null) {
            return recordFactory.buildConsumerParkedRecord(rawMessage, parkedClaimRecord.id(), record.topic(),
                    record.partition(), registeredListener.definition().getGroup(), record.offset(),
                    registeredListener.definition().getId(), code, result, traceParent, traceState);
        }
        return recordFactory.buildRawConsumerParkedRecord(record.topic(), parkedClaimRecord.id(), record.partition(),
                registeredListener.definition().getGroup(), record.offset(), registeredListener.definition().getId(),
                ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.DIGEST), "",
                ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_KEY),
                ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.TYPE),
                ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.SUBTYPE), code, result,
                record.payload(), traceParent, traceState);
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<?> tryDeserializeRawMessage(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            return digestGenerator.deserialize(payload);
        }
        catch (Exception exception) {
            return null;
        }
    }

    /**
     * retry 停车先写入 parked record，再切换 claim 状态；切换失败时必须回滚 parked record。
     */
    private void rollbackParkedRecord(RegisteredListener registeredListener, ConsumerParkedRecord parkedRecord) {
        try {
            consumerParkedStore.deleteConsumerParkedRecord(parkedRecord.id());
        }
        catch (Exception rollbackException) {
            ReliableMessageTraceEventLogger.error("rm.consume.park_rollback_fail",
                    ConsumerTraceFields.parked(registeredListener, parkedRecord),
                    "停车 claim 切换失败后，已写入的 parked record 回滚删除失败", rollbackException);
        }
    }

    private ConsumerFailurePolicy resolveFailurePolicy(RegisteredListener registeredListener) {
        ConsumerFailurePolicy configured = registeredListener.definition().getFailurePolicy();
        return configured == null ? ConsumerFailurePolicy.BLOCK : configured;
    }

    private Duration resolveClaimTimeout(RegisteredListener registeredListener) {
        Duration timeout = registeredListener.definition().getTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return defaultTimeout;
        }
        return timeout;
    }

    private String buildConsumerRetryOwner(ConsumerRetryRecord retryRecord) {
        return retryRecord.listenerId() + "|retry|" + retryRecord.id() + "|" + UUID.randomUUID();
    }

    private String buildConsumerBlockRecordId(String claimId) {
        return claimId + "-block";
    }

}
