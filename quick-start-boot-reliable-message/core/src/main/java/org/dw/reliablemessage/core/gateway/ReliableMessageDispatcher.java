package org.dw.reliablemessage.core.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.dw.reliablemessage.api.exception.ReliableMessageSendException;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageSendObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.support.ReliableMessageAsyncOperations;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;

/**
 * 可靠消息发送分发器。
 */
public class ReliableMessageDispatcher {

    private final MessageTransportSender transportSender;
    private final ProducerLogStore producerLogStore;
    private final ReliableMessageNormalizer normalizer;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final ReliableMessageRecordFactory recordFactory;
    private final Duration defaultTimeout;
    private final Duration dispatchHeartbeatInterval;
    private final ReliableMessageObservationCollector observationCollector;
    private final ReliableMessageTraceContextBridge traceContextBridge;

    public ReliableMessageDispatcher(MessageTransportSender transportSender,
                                     ProducerLogStore producerLogStore,
                                     ReliableMessageNormalizer normalizer,
                                     ReliableMessageDigestGenerator digestGenerator,
                                     ReliableMessageRecordFactory recordFactory,
                                     Duration defaultTimeout,
                                     ReliableMessageObservationCollector observationCollector,
                                     ReliableMessageTraceContextBridge traceContextBridge) {
        this(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, defaultTimeout,
                resolveDispatchHeartbeatInterval(defaultTimeout), observationCollector, traceContextBridge);
    }

    ReliableMessageDispatcher(MessageTransportSender transportSender,
                              ProducerLogStore producerLogStore,
                              ReliableMessageNormalizer normalizer,
                              ReliableMessageDigestGenerator digestGenerator,
                              ReliableMessageRecordFactory recordFactory,
                              Duration defaultTimeout,
                              Duration dispatchHeartbeatInterval,
                              ReliableMessageObservationCollector observationCollector,
                              ReliableMessageTraceContextBridge traceContextBridge) {
        this.transportSender = transportSender;
        this.producerLogStore = producerLogStore;
        this.normalizer = normalizer;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.defaultTimeout = defaultTimeout;
        this.dispatchHeartbeatInterval = dispatchHeartbeatInterval;
        this.observationCollector = observationCollector == null
                ? ReliableMessageObservationCollector.NO_OP
                : observationCollector;
        this.traceContextBridge = traceContextBridge == null
                ? ReliableMessageTraceContextBridge.NO_OP
                : traceContextBridge;
    }

    public CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message) {
        ReliableMessage<?> normalized = normalizer.normalize(message);
        ReliableMessageSendObservationContext sendContext = buildSendObservationContext("async", normalized);
        ReliableMessageObservationHandle observationHandle = observationCollector.startSend(sendContext);
        Instant requestTime = Instant.now();
        String params = normalized.toString();
        Map<String, String> traceContext = traceContextBridge.captureCurrentContext();
        ProcessingMessageRecord processingRecord = recordFactory.buildProcessingRecord(normalized)
                .withTraceContext(traceContext.get(ReliableMessageTraceLogKeys.TRACE_PARENT), traceContext.get(ReliableMessageTraceLogKeys.TRACE_STATE));
        try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
            producerLogStore.saveProcessingRecord(processingRecord);
            saveRequestLogSafely(
                    recordFactory.buildAcceptedRequestLog(normalized, "sendAsync", requestTime, 0, params),
                    buildSendFields(sendContext, normalized, null, null,
                            "reliable-message.send.request-log", "request-log-fail"),
                    "异步发送请求日志落库失败"
            );
            ReliableMessageTraceEventLogger.info("rm.send.accepted", buildSendFields(sendContext, normalized, null, null, "0", "accepted"), "可靠消息发送已受理");
        }
        return dispatch(normalized, false, observationHandle, traceContext, sendContext);
    }

    public ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout) {
        ReliableMessage<?> normalized = normalizer.normalize(message);
        ReliableMessageSendObservationContext sendContext = buildSendObservationContext("sync", normalized);
        ReliableMessageObservationHandle observationHandle = observationCollector.startSend(sendContext);
        Instant requestTime = Instant.now();
        String params = normalized.toString();
        Map<String, String> traceContext = traceContextBridge.captureCurrentContext();
        ProcessingMessageRecord processingRecord = recordFactory.buildProcessingRecord(normalized)
                .withTraceContext(traceContext.get(ReliableMessageTraceLogKeys.TRACE_PARENT), traceContext.get(ReliableMessageTraceLogKeys.TRACE_STATE));
        try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
            producerLogStore.saveProcessingRecord(processingRecord);
            ReliableMessageTraceEventLogger.info("rm.send.accepted", buildSendFields(sendContext, normalized, null, null, "0", "accepted"), "可靠消息发送已受理");
        }
        try {
            ReliableMessageSendResult sendResult = dispatch(normalized, false, observationHandle, traceContext, sendContext).get(
                    (timeout == null ? defaultTimeout : timeout).toMillis(),
                    TimeUnit.MILLISECONDS
            );
            if (sendResult.success()) {
                saveRequestLogSafely(
                        recordFactory.buildAcceptedRequestLog(
                                normalized,
                                "sendSync",
                                requestTime,
                                (int) Duration.between(requestTime, Instant.now()).toMillis(),
                                params
                        ),
                        buildSendFields(sendContext, normalized, sendResult.partition(), sendResult.offset(),
                                "reliable-message.send.request-log", "request-log-fail"),
                        "同步发送成功后请求日志落库失败"
                );
            } else {
                saveRequestLogSafely(
                        recordFactory.buildFailedRequestLog(
                                normalized,
                                "sendSync",
                                requestTime,
                                (int) Duration.between(requestTime, Instant.now()).toMillis(),
                                params,
                                sendResult.message()
                        ),
                        buildSendFields(sendContext, normalized, null, null,
                                "reliable-message.send.request-log", "request-log-fail"),
                        "同步发送失败后请求日志落库失败"
                );
            }
            return sendResult;
        } catch (Exception exception) {
            saveRequestLogSafely(
                    recordFactory.buildFailedRequestLog(
                            normalized,
                            "sendSync",
                            requestTime,
                            (int) Duration.between(requestTime, Instant.now()).toMillis(),
                            params,
                            exception.getMessage()
                    ),
                    buildSendFields(sendContext, normalized, null, null,
                            "reliable-message.send.request-log", "request-log-fail"),
                    "同步发送异常后请求日志落库失败"
            );
            throw new ReliableMessageSendException("同步发送消息失败", exception, true,
                    Map.of("digest", normalized.getDigest(), "topic", normalized.getTopic()));
        }
    }

    public CompletableFuture<ReliableMessageSendResult> resend(ProcessingMessageRecord processingRecord) {
        ReliableMessage<?> message = digestGenerator.deserialize(processingRecord.messageJson());
        ReliableMessage<?> normalized = ReliableMessage.statusChangedTo(
                normalizer.normalize(message),
                ReliableMessageStatus.COMPENSATE
        );
        Map<String, String> traceContext = buildTraceContext(processingRecord.traceParent(), processingRecord.traceState());
        try (ReliableMessageTraceContextBridge.TraceScope ignored = traceContextBridge.openScope(traceContext)) {
            ReliableMessageSendObservationContext sendContext = buildSendObservationContext("compensation", normalized);
            ReliableMessageObservationHandle observationHandle = observationCollector.startSend(sendContext);
            return dispatch(normalized, true, observationHandle, traceContext, sendContext);
        }
    }

    private CompletableFuture<ReliableMessageSendResult> dispatch(ReliableMessage<?> normalized,
                                                                  boolean compensationMode,
                                                                  ReliableMessageObservationHandle observationHandle,
                                                                  Map<String, String> traceContext,
                                                                  ReliableMessageSendObservationContext sendContext) {
        CompletableFuture<TransportSendResult> sendFuture;
        try {
            sendFuture = transportSender.send(normalized);
        } catch (Exception exception) {
            try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(traceContext);
                 ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                handleSendFailure(normalized, exception, compensationMode, sendContext);
                ReliableMessageTraceEventLogger.error("rm.send.fail",
                        buildSendFields(sendContext, normalized, null, null, "reliable-message.send", exception.getMessage()),
                        "可靠消息发送失败",
                        exception);
                observationHandle.stop("fail", "reliable-message.send", exception);
                return CompletableFuture.completedFuture(ReliableMessageSendResult.failure(
                        normalized.getDigest(),
                        "reliable-message.send",
                        exception.getMessage()
                ));
            }
        }
        scheduleProcessingHeartbeat(normalized.getDigest(), sendFuture);
        return sendFuture.handle((transportSendResult, throwable) -> {
            try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(traceContext);
                 ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                if (throwable == null) {
                    handleSendSuccess(normalized, transportSendResult, sendContext);
                    ReliableMessageTraceEventLogger.info("rm.send.success",
                            buildSendFields(sendContext, normalized, transportSendResult.partition(), transportSendResult.offset(), "0", "success"),
                            "可靠消息发送成功");
                    observationHandle.stop("success", "0", null);
                    return ReliableMessageSendResult.success(normalized.getDigest(),
                            transportSendResult.partition(), transportSendResult.offset());
                }
                handleSendFailure(normalized, throwable, compensationMode, sendContext);
                ReliableMessageTraceEventLogger.error("rm.send.fail",
                        buildSendFields(sendContext, normalized, null, null, "reliable-message.send", throwable.getMessage()),
                        "可靠消息发送失败",
                        throwable);
                observationHandle.stop("fail", "reliable-message.send", throwable);
                return ReliableMessageSendResult.failure(normalized.getDigest(),
                        "reliable-message.send", throwable.getMessage());
            }
        });
    }

    private void handleSendSuccess(ReliableMessage<?> normalized,
                                   TransportSendResult sendResult,
                                   ReliableMessageSendObservationContext sendContext) {
        producerLogStore.findProcessingRecord(normalized.getDigest()).ifPresent(record -> {
            ProcessingMessageRecord successRecord = record.withSendSuccess(sendResult.partition(), sendResult.offset());
            try {
                producerLogStore.updateProcessingRecord(successRecord);
                producerLogStore.saveArchivedRecord(recordFactory.buildArchivedRecord(successRecord));
                producerLogStore.deleteProcessingRecord(successRecord.id());
            } catch (Exception exception) {
                ReliableMessageTraceEventLogger.error("rm.send.persistence_fail",
                        buildSendFields(sendContext, normalized, sendResult.partition(), sendResult.offset(),
                                "reliable-message.send.persistence", exception.getMessage()),
                        "可靠消息发送成功后持久化发送结果失败",
                        exception);
            }
        });
    }

    private void handleSendFailure(ReliableMessage<?> normalized,
                                   Throwable throwable,
                                   boolean compensationMode,
                                   ReliableMessageSendObservationContext sendContext) {
        producerLogStore.findProcessingRecord(normalized.getDigest()).ifPresent(record -> {
            ProcessingMessageRecord failedRecord = compensationMode
                    ? record.markFailed()
                    : record.withStatus(ReliableMessageStatus.FAIL);
            try {
                producerLogStore.updateProcessingRecord(failedRecord);
            } catch (Exception persistenceException) {
                ReliableMessageTraceEventLogger.error("rm.send.persistence_fail",
                        buildSendFields(sendContext, normalized, null, null,
                                "reliable-message.send.persistence", persistenceException.getMessage()),
                        "可靠消息发送失败后持久化失败状态失败",
                        persistenceException);
            }
        });
    }

    private ReliableMessageSendObservationContext buildSendObservationContext(String mode, ReliableMessage<?> normalized) {
        ReliableMessageSendMetadataHolder.SendMetadata metadata = ReliableMessageSendMetadataHolder.get();
        String provider = metadata != null && metadata.provider() != null && !metadata.provider().isBlank()
                ? metadata.provider()
                : ReliableMessageProviderDetector.detect(normalized.getTopic(), "");
        return new ReliableMessageSendObservationContext(
                mode,
                provider,
                metadata == null ? "" : metadata.publisher(),
                normalized.getTopic(),
                normalized.getType(),
                normalized.getSubtype(),
                normalized.getDigest(),
                normalized.getMessageKey()
        );
    }

    private Map<String, String> buildSendFields(ReliableMessageSendObservationContext context,
                                                ReliableMessage<?> message,
                                                Integer partition,
                                                Long offset,
                                                String code,
                                                String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, context.provider());
        fields.put(ReliableMessageTraceLogKeys.PUBLISHER, context.publisher());
        fields.put(ReliableMessageTraceLogKeys.TOPIC, context.topic());
        fields.put(ReliableMessageTraceLogKeys.TYPE, context.type());
        fields.put(ReliableMessageTraceLogKeys.SUBTYPE, context.subtype());
        fields.put(ReliableMessageTraceLogKeys.DIGEST, context.digest());
        fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, context.messageKey());
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        if (partition != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(partition));
        }
        if (offset != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(offset));
        }
        return fields;
    }

    private Map<String, String> buildTraceContext(String traceParent, String traceState) {
        Map<String, String> traceContext = new LinkedHashMap<>();
        if (traceParent != null && !traceParent.isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_PARENT, traceParent);
        }
        if (traceState != null && !traceState.isBlank()) {
            traceContext.put(ReliableMessageTraceLogKeys.TRACE_STATE, traceState);
        }
        return traceContext;
    }

    private void saveRequestLogSafely(org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord requestLog,
                                      Map<String, String> fields,
                                      String message) {
        try {
            producerLogStore.saveRequestLog(requestLog);
        } catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.send.request_log_fail", fields, message, exception);
        }
    }

    private void scheduleProcessingHeartbeat(String digest, CompletableFuture<?> sendFuture) {
        if (dispatchHeartbeatInterval == null
                || dispatchHeartbeatInterval.isZero()
                || dispatchHeartbeatInterval.isNegative()) {
            return;
        }
        ReliableMessageAsyncOperations.runDelayed(dispatchHeartbeatInterval.toMillis(), TimeUnit.MILLISECONDS, () -> {
            if (sendFuture.isDone()) {
                return;
            }
            try {
                producerLogStore.touchDispatchingRecord(digest);
            } catch (Exception ignored) {
                // 心跳刷新失败不影响当前发送结果，只作为补偿恢复的增强信号。
            }
            if (!sendFuture.isDone()) {
                scheduleProcessingHeartbeat(digest, sendFuture);
            }
        });
    }

    private static Duration resolveDispatchHeartbeatInterval(Duration defaultTimeout) {
        if (defaultTimeout == null || defaultTimeout.isZero() || defaultTimeout.isNegative()) {
            return Duration.ofSeconds(1);
        }
        long millis = Math.max(250L, Math.min(TimeUnit.SECONDS.toMillis(30), defaultTimeout.toMillis() / 3));
        return Duration.ofMillis(millis);
    }
}
