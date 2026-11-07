package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.exception.ReliableMessageDecodeException;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.dw.reliablemessage.api.listener.ListenerMode;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;

/**
 * 单条消费处理器，集中维护 claim、业务调用、失败决策和停车回滚语义。
 */
final class ConsumerRecordProcessor {

    private final ConsumerClaimStore consumerClaimStore;

    private final ConsumerParkedStore consumerParkedStore;

    private final ConsumerWorkStore consumerWorkStore;

    private final ConsumerRetryHandoff consumerRetryHandoff;

    private final ReliableMessageDigestGenerator digestGenerator;

    private final ReliableMessageRecordFactory recordFactory;

    private final Duration defaultTimeout;

    private final ReliableMessageObservationCollector observationCollector;

    private final ReliableMessageTraceContextBridge traceContextBridge;

    private final BusinessMessageInvoker businessMessageInvoker;

    private final ConsumerFailureDecisionEngine failureDecisionEngine;

    ConsumerRecordProcessor(ConsumerClaimStore consumerClaimStore, ConsumerParkedStore consumerParkedStore,
            ConsumerWorkStore consumerWorkStore, ConsumerRetryHandoff consumerRetryHandoff,
            ReliableMessageDigestGenerator digestGenerator, ReliableMessageRecordFactory recordFactory,
            Duration defaultTimeout, ReliableMessageObservationCollector observationCollector,
            ReliableMessageTraceContextBridge traceContextBridge, BusinessMessageInvoker businessMessageInvoker,
            ConsumerFailureDecisionEngine failureDecisionEngine) {
        this.consumerClaimStore = consumerClaimStore;
        this.consumerParkedStore = consumerParkedStore;
        this.consumerWorkStore = consumerWorkStore;
        this.consumerRetryHandoff = consumerRetryHandoff;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.defaultTimeout = defaultTimeout;
        this.observationCollector = observationCollector;
        this.traceContextBridge = traceContextBridge;
        this.businessMessageInvoker = businessMessageInvoker;
        this.failureDecisionEngine = failureDecisionEngine;
    }

    RecordProcessResult processRecord(RegisteredListener registeredListener, TransportMessageRecord record) {
        Instant begin = Instant.now();
        String code = "0";
        String result = "OK";
        String observationResult = RecordProcessResult.SUCCESS.observationResult();
        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = null;
        ConsumerMessageRecord candidateConsumerMessageRecord = null;
        RecordProcessResult processResult = RecordProcessResult.SUCCESS;
        try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge
            .openScope(record.attributes())) {
            ReliableMessageConsumeObservationContext observationContext = buildObservationContext(registeredListener,
                    record);
            ReliableMessageObservationHandle observationHandle = observationCollector.startConsume(observationContext);
            try {
                ReliableMessageTraceEventLogger.info("rm.consume.received",
                        ConsumerTraceFields.receive(registeredListener, record, "0", "received"), "可靠消息已收到，等待解码处理");
                decodedMessage = decodeMessage(registeredListener, record);
                observationHandle.enrichMessage(decodedMessage);
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    candidateConsumerMessageRecord = recordFactory.buildConsumerMessageRecord(decodedMessage,
                            record.topic(), record.partition(), registeredListener.definition().getGroup(),
                            record.offset());
                    String claimOwner = buildClaimOwner(registeredListener, record);
                    candidateConsumerMessageRecord = candidateConsumerMessageRecord.withClaimOwner(claimOwner);
                    ConsumerMessageClaimResult claimResult = consumerClaimStore.tryClaimConsumerMessageRecord(
                            candidateConsumerMessageRecord, resolveClaimTimeout(registeredListener));
                    RecordProcessResult existingClaimResult = handleExistingClaim(registeredListener, record,
                            decodedMessage, claimResult);
                    if (existingClaimResult != null) {
                        code = existingClaimResult.code();
                        result = describeResult(existingClaimResult);
                        observationResult = existingClaimResult.observationResult();
                        processResult = existingClaimResult;
                        return processResult;
                    }
                    String claimId = candidateConsumerMessageRecord.id();
                    try (LeaseGuard leaseGuard = LeaseGuard.start(
                            () -> consumerClaimStore.renewConsumerMessageClaim(claimId, claimOwner, Instant.now()),
                            resolveClaimTimeout(registeredListener), "reliable-message-consumer-claim-renew",
                            "消费 claim owner 已失效，当前处理线程停止提交结果")) {
                        invokeBusinessHandler(registeredListener, decodedMessage);
                        leaseGuard.assertActive();
                        ReliableMessageTraceEventLogger.info("rm.consume.handle_success",
                                ConsumerTraceFields.message(registeredListener, record, decodedMessage, "0", "success"),
                                "可靠消息消费处理成功");
                    }
                    catch (Exception exception) {
                        ConsumerFailureDecision failureDecision = failureDecisionEngine.decide(
                                resolveFailurePolicy(registeredListener),
                                registeredListener.definition().getRetryOptions(), 1);
                        RecordProcessResult failureProcessResult = handleBusinessFailureDecision(registeredListener,
                                record, decodedMessage, candidateConsumerMessageRecord, claimOwner, failureDecision,
                                RecordProcessResult.HANDLE_FAIL.code(), ConsumerTraceFields.describeFailure(exception));
                        if (failureProcessResult == RecordProcessResult.RETRY_HANDOFF) {
                            code = failureProcessResult.code();
                            result = "业务失败已转入应用侧 retry，当前投递完成 handoff";
                            observationResult = failureProcessResult.observationResult();
                            processResult = failureProcessResult;
                            return processResult;
                        }
                        throw exception;
                    }
                    processResult = confirmConsumption(registeredListener, record, decodedMessage,
                            candidateConsumerMessageRecord, claimOwner);
                    code = processResult.code();
                    result = describeResult(processResult);
                    observationResult = processResult.observationResult();
                    if (processResult != RecordProcessResult.SUCCESS) {
                        return processResult;
                    }
                }
            }
            catch (ReliableMessageDecodeException decodeException) {
                code = decodeException.getCode();
                result = decodeException.getMessage();
                observationResult = RecordProcessResult.DECODE_FAIL.observationResult();
                processResult = RecordProcessResult.DECODE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.decode_fail",
                        ConsumerTraceFields.receive(registeredListener, record, code, result), "可靠消息解码失败",
                        decodeException);
                processResult = parkFailureIfConfigured(registeredListener, record, null, null, code, result,
                        processResult);
                observationResult = processResult.observationResult();
            }
            catch (ReliableMessageHandleException handleException) {
                code = handleException.getCode();
                result = handleException.getMessage();
                observationResult = RecordProcessResult.HANDLE_FAIL.observationResult();
                processResult = RecordProcessResult.HANDLE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        ConsumerTraceFields.message(registeredListener, record, decodedMessage, code, result),
                        "可靠消息业务处理失败", handleException);
                processResult = parkFailureIfConfigured(registeredListener, record, decodedMessage,
                        candidateConsumerMessageRecord, code, result, processResult);
                observationResult = processResult.observationResult();
            }
            catch (Exception exception) {
                code = "reliable-message.consume";
                result = exception.getMessage();
                observationResult = RecordProcessResult.CONSUME_FAIL.observationResult();
                processResult = RecordProcessResult.CONSUME_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        ConsumerTraceFields.message(registeredListener, record, decodedMessage, code, result),
                        "可靠消息消费链路失败", exception);
            }
            finally {
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    observationHandle.stop(observationResult, code,
                            "0".equals(code) ? null : new IllegalStateException(result));
                }
                saveConsumerWorkRecord(registeredListener, record, decodedMessage, begin, code, result);
            }
        }
        return processResult;
    }

    private ReliableMessageConsumeObservationContext buildObservationContext(RegisteredListener registeredListener,
            TransportMessageRecord record) {
        return new ReliableMessageConsumeObservationContext(
                registeredListener.definition().getMode() == ListenerMode.ANNOTATED_METHOD ? "annotated" : "handler",
                ReliableMessageProviderDetector.detect(record.topic(),
                        registeredListener.definition().getSubscriptionType()),
                registeredListener.definition().getSubscription(), registeredListener.definition().getId(),
                record.topic(), registeredListener.definition().getGroup());
    }

    private RecordProcessResult handleExistingClaim(RegisteredListener registeredListener,
            TransportMessageRecord record, org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageClaimResult claimResult) {
        if (claimResult == null || claimResult == ConsumerMessageClaimResult.ACQUIRED) {
            return null;
        }
        RecordProcessResult result = switch (claimResult) {
            case ALREADY_CONSUMED -> RecordProcessResult.DUPLICATE;
            case ALREADY_PARKED -> RecordProcessResult.PARKED_DUPLICATE;
            case IN_PROGRESS -> RecordProcessResult.IN_PROGRESS;
            case ACQUIRED -> throw new IllegalStateException("已获取消费 claim，不应按已存在状态处理");
        };
        logExistingClaim(registeredListener, record, decodedMessage, result);
        return result;
    }

    private void logExistingClaim(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, RecordProcessResult result) {
        ClaimLogDetails details = claimLogDetails(result);
        ReliableMessageTraceEventLogger.warn(details.event(), ConsumerTraceFields.message(registeredListener, record,
                decodedMessage, result.code(), describeResult(result)), details.message());
    }

    private ClaimLogDetails claimLogDetails(RecordProcessResult result) {
        return switch (result) {
            case DUPLICATE -> new ClaimLogDetails("rm.consume.duplicate", "可靠消息命中重复消费");
            case PARKED_DUPLICATE -> new ClaimLogDetails("rm.consume.parked_duplicate", "可靠消息已命中停车场，本次投递直接放行提交");
            default -> new ClaimLogDetails("rm.consume.in_progress", "可靠消息命中处理中 claim，本次投递保持阻断");
        };
    }

    private record ClaimLogDetails(String event, String message) {
    }

    private RecordProcessResult parkFailureIfConfigured(RegisteredListener registeredListener,
            TransportMessageRecord record, org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageRecord consumerMessageRecord, String code, String result,
            RecordProcessResult failureResult) {
        return tryParkFailedRecord(registeredListener, record, decodedMessage, consumerMessageRecord, code, result,
                failureResult) ? RecordProcessResult.PARKED : failureResult;
    }

    private String describeResult(RecordProcessResult result) {
        if (result == RecordProcessResult.DUPLICATE) {
            return "消息已消费，忽略重复投递";
        }
        if (result == RecordProcessResult.PARKED_DUPLICATE) {
            return "消息已进入停车场，忽略重复投递";
        }
        if (result == RecordProcessResult.IN_PROGRESS) {
            return "消息仍在处理中，本次投递暂不放行提交";
        }
        if (result == RecordProcessResult.CLAIM_OWNER_LOST) {
            return "消费处理成功，但 claim 已被其他 owner 接管";
        }
        if (result == RecordProcessResult.CONFIRM_PENDING) {
            return "消费处理成功，但消费确认落库失败";
        }
        return "OK";
    }

    private RecordProcessResult confirmConsumption(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageRecord consumerMessageRecord, String claimOwner) {
        try {
            if (consumerClaimStore.markConsumerMessageConsumed(consumerMessageRecord.id(), claimOwner)) {
                return RecordProcessResult.SUCCESS;
            }
            ReliableMessageTraceEventLogger.warn("rm.consume.claim_owner_lost",
                    ConsumerTraceFields.message(registeredListener, record, decodedMessage,
                            RecordProcessResult.CLAIM_OWNER_LOST.code(), "消费处理成功，但 claim 已被其他 owner 接管"),
                    "消费处理成功后确认失败，当前处理线程已失去 claim owner");
            return RecordProcessResult.CLAIM_OWNER_LOST;
        }
        catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.consume.confirm_fail",
                    ConsumerTraceFields.message(registeredListener, record, decodedMessage,
                            "reliable-message.consume-confirm", "消费处理成功，但消费确认落库失败"),
                    "可靠消息消费确认落库失败，主业务已执行成功", exception);
            return RecordProcessResult.CONFIRM_PENDING;
        }
    }

    private Duration resolveClaimTimeout(RegisteredListener registeredListener) {
        Duration timeout = registeredListener.definition().getTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return defaultTimeout;
        }
        return timeout;
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<?> decodeMessage(RegisteredListener registeredListener,
            TransportMessageRecord record) {
        try {
            return digestGenerator.deserialize(record.payload(), registeredListener.definition().getPayloadType());
        }
        catch (Exception exception) {
            throw new ReliableMessageDecodeException("反序列化消费消息失败", exception,
                    failureAttributes(registeredListener, record));
        }
    }

    private Map<String, Object> failureAttributes(RegisteredListener registeredListener,
            TransportMessageRecord record) {
        Map<String, Object> attributes = new java.util.LinkedHashMap<>();
        attributes.put("topic", record.topic());
        attributes.put("partition", record.partition());
        if (record.offset() != null) {
            attributes.put("offset", record.offset());
        }
        if (record.cursor() != null) {
            attributes.put("cursor", record.cursor());
        }
        attributes.put("listenerId", registeredListener.definition().getId());
        return attributes;
    }

    private void invokeBusinessHandler(RegisteredListener registeredListener,
            org.dw.reliablemessage.api.model.ReliableMessage<?> message) {
        businessMessageInvoker.invoke(registeredListener, message);
    }

    void saveConsumerWorkRecord(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, Instant begin, String code,
            String result) {
        try {
            ConsumerWorkRecord workRecord;
            if (decodedMessage != null) {
                workRecord = recordFactory.buildConsumerWorkRecord(decodedMessage, record.topic(), record.partition(),
                        registeredListener.definition().getGroup(), record.offset(), begin,
                        (int) Duration.between(begin, Instant.now()).toMillis(), code, result);
            }
            else {
                workRecord = recordFactory.buildRawConsumerWorkRecord(record.topic(), record.partition(),
                        registeredListener.definition().getGroup(), record.offset(), begin,
                        (int) Duration.between(begin, Instant.now()).toMillis(), code, result, record.payload());
            }
            consumerWorkStore.saveConsumerWorkRecord(workRecord);
        }
        catch (Exception ignored) {
        }
    }

    private void markConsumerMessageFailed(ConsumerMessageRecord consumerMessageRecord) {
        if (consumerMessageRecord == null) {
            return;
        }
        String claimOwner = consumerMessageRecord.claimOwner();
        if (claimOwner == null || claimOwner.isBlank()) {
            consumerClaimStore.markConsumerMessageFailed(consumerMessageRecord.id());
            return;
        }
        consumerClaimStore.markConsumerMessageFailed(consumerMessageRecord.id(), claimOwner);
    }

    private RecordProcessResult handleBusinessFailureDecision(RegisteredListener registeredListener,
            TransportMessageRecord record, org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageRecord claimedRecord, String claimOwner, ConsumerFailureDecision failureDecision,
            String code, String result) {
        if (failureDecision.action() == ConsumerFailureDecision.Action.SCHEDULE_RETRY) {
            return scheduleConsumerRetry(registeredListener, record, decodedMessage, claimedRecord, claimOwner,
                    failureDecision, code, result);
        }
        if (failureDecision.action() == ConsumerFailureDecision.Action.PARK_AND_ADVANCE) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        markConsumerMessageFailed(claimedRecord);
        return RecordProcessResult.HANDLE_FAIL;
    }

    private RecordProcessResult scheduleConsumerRetry(RegisteredListener registeredListener,
            TransportMessageRecord record, org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageRecord claimedRecord, String claimOwner, ConsumerFailureDecision failureDecision,
            String code, String result) {
        if (claimedRecord == null) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        Instant now = Instant.now();
        ConsumerRetryOptions retryOptions = registeredListener.definition().getRetryOptions();
        ConsumerRetryRecord retryRecord = new ConsumerRetryRecord(
                buildConsumerRetryRecordId(claimedRecord.id(), failureDecision.nextAttempt()), claimedRecord.id(),
                registeredListener.definition().getId(), record.topic(), record.partition(),
                registeredListener.definition().getGroup(), record.offset(), claimedRecord.messageKey(),
                claimedRecord.digest(), claimedRecord.messageId(), record.payload(), record.attributes(),
                failureDecision.nextAttempt(), retryOptions.maxAttempts(), now.plus(failureDecision.nextBackoff()),
                code, result, ConsumerRetryState.WAITING, "", null, now, now);
        ConsumerBlockRecord blockRecord = new ConsumerBlockRecord(buildConsumerBlockRecordId(claimedRecord.id()),
                claimedRecord.id(), retryRecord.id(), registeredListener.definition().getId(), record.topic(),
                record.partition(), registeredListener.definition().getGroup(), record.offset(),
                claimedRecord.messageKey(), claimedRecord.digest(), claimedRecord.messageId(), code, result,
                ConsumerBlockState.ACTIVE, now, now);
        // retry task、durable block 和 claim 等待态必须由 store 作为一个交接单元完成，
        // 避免进程在三步之间崩溃后留下“有 retry/block 但 claim 未等待”的不可恢复半状态。
        if (!consumerRetryHandoff.handoffConsumerMessageToRetry(
                new ConsumerRetryHandoffCommand(claimedRecord.id(), claimOwner, retryRecord, blockRecord, now))) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        ReliableMessageTraceEventLogger.warn("rm.consume.retry_scheduled",
                ConsumerTraceFields.message(registeredListener, record, decodedMessage, code, result),
                "可靠消息业务处理失败，已转入应用侧延迟重试");
        return RecordProcessResult.RETRY_HANDOFF;
    }

    private boolean tryParkFailedRecord(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, ConsumerMessageRecord claimedRecord,
            String code, String result, RecordProcessResult failureResult) {
        if (!shouldParkFailure(registeredListener, failureResult)) {
            return false;
        }
        ConsumerParkedRecord parkedRecord = null;
        boolean parkedRecordSaved = false;
        try {
            ConsumerMessageRecord parkedClaimRecord = buildParkedClaimRecord(registeredListener, record, decodedMessage,
                    claimedRecord);
            parkedRecord = buildParkedRecord(registeredListener, record, decodedMessage, parkedClaimRecord, code,
                    result);
            consumerParkedStore.saveConsumerParkedRecord(parkedRecord);
            parkedRecordSaved = true;
            parkConsumerClaim(parkedClaimRecord);
            ReliableMessageTraceEventLogger.warn("rm.consume.parked",
                    ConsumerTraceFields.parked(registeredListener, parkedRecord), "可靠消息已写入停车场，并放行后续连续区间 ack");
            observationCollector.recordParked(
                    ReliableMessageProviderDetector.detect(parkedRecord.topic(),
                            registeredListener.definition().getSubscriptionType()),
                    parkedRecord.topic(), parkedRecord.type(), parkedRecord.subtype());
            return true;
        }
        catch (Exception exception) {
            if (parkedRecordSaved && parkedRecord != null) {
                rollbackParkedRecord(registeredListener, parkedRecord);
            }
            ReliableMessageTraceEventLogger.error("rm.consume.park_fail",
                    ConsumerTraceFields.parkFailure(registeredListener, record, decodedMessage, code, result),
                    "可靠消息停车落库失败，当前记录继续保持阻断", exception);
            return false;
        }
    }

    private void parkConsumerClaim(ConsumerMessageRecord parkedClaimRecord) {
        String claimOwner = parkedClaimRecord.claimOwner();
        if (claimOwner == null || claimOwner.isBlank()) {
            consumerClaimStore.parkConsumerMessageRecord(parkedClaimRecord);
            return;
        }
        if (!consumerClaimStore.parkConsumerMessageRecord(parkedClaimRecord.id(), claimOwner, parkedClaimRecord)) {
            throw new IllegalStateException("消费 claim 已被其他 owner 接管，不能进入停车场: " + parkedClaimRecord.id());
        }
    }

    /**
     * 停车流程先写 parked record，再切 claim 到 PARKED。 如果第二步失败，这里必须尽力回滚第一步，避免留下“看起来可回放、实际上 claim
     * 还没 parked”的脏记录。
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

    private boolean shouldParkFailure(RegisteredListener registeredListener, RecordProcessResult failureResult) {
        ConsumerFailurePolicy failurePolicy = resolveFailurePolicy(registeredListener);
        if (failurePolicy != ConsumerFailurePolicy.PARK_AND_ADVANCE) {
            return false;
        }
        return failureResult == RecordProcessResult.DECODE_FAIL || failureResult == RecordProcessResult.HANDLE_FAIL;
    }

    private ConsumerFailurePolicy resolveFailurePolicy(RegisteredListener registeredListener) {
        ConsumerFailurePolicy configured = registeredListener.definition().getFailurePolicy();
        return configured == null ? ConsumerFailurePolicy.BLOCK : configured;
    }

    private String buildConsumerRetryRecordId(String claimId, int attempt) {
        return claimId + "-retry-" + attempt;
    }

    private String buildConsumerBlockRecordId(String claimId) {
        return claimId + "-block";
    }

    private ConsumerMessageRecord buildParkedClaimRecord(RegisteredListener registeredListener,
            TransportMessageRecord record, org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
            ConsumerMessageRecord claimedRecord) {
        if (claimedRecord != null) {
            return claimedRecord.withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        if (decodedMessage != null) {
            return recordFactory
                .buildConsumerMessageRecord(decodedMessage, record.topic(), record.partition(),
                        registeredListener.definition().getGroup(), record.offset())
                .withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        org.dw.reliablemessage.api.model.ReliableMessage<?> rawMessage = tryDeserializeRawMessage(record.payload());
        if (rawMessage != null) {
            return recordFactory
                .buildConsumerMessageRecord(rawMessage, record.topic(), record.partition(),
                        registeredListener.definition().getGroup(), record.offset())
                .withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        return recordFactory
            .buildRawConsumerMessageRecord(
                    ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.DIGEST),
                    ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_ID),
                    record.topic(), record.partition(), registeredListener.definition().getGroup(), record.offset(),
                    ConsumerTraceFields.frameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_KEY))
            .withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
    }

    private ConsumerParkedRecord buildParkedRecord(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, ConsumerMessageRecord parkedClaimRecord,
            String code, String result) {
        String traceParent = ConsumerTraceFields.traceAttribute(record, ReliableMessageTraceLogKeys.TRACE_PARENT);
        String traceState = ConsumerTraceFields.traceAttribute(record, ReliableMessageTraceLogKeys.TRACE_STATE);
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

    private String buildClaimOwner(RegisteredListener registeredListener, TransportMessageRecord record) {
        return registeredListener.definition().getId() + "|" + record.topic() + "|" + record.partition() + "|"
                + (record.offset() == null ? "na" : record.offset()) + "|" + java.util.UUID.randomUUID();
    }

}
