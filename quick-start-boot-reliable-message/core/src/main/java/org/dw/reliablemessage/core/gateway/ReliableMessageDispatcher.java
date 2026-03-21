package org.dw.reliablemessage.core.gateway;

import java.time.Duration;
import java.time.Instant;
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
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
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
    private final ReliableMessageObservationCollector observationCollector;

    public ReliableMessageDispatcher(MessageTransportSender transportSender,
                                     ProducerLogStore producerLogStore,
                                     ReliableMessageNormalizer normalizer,
                                     ReliableMessageDigestGenerator digestGenerator,
                                     ReliableMessageRecordFactory recordFactory,
                                     Duration defaultTimeout,
                                     ReliableMessageObservationCollector observationCollector) {
        this.transportSender = transportSender;
        this.producerLogStore = producerLogStore;
        this.normalizer = normalizer;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.defaultTimeout = defaultTimeout;
        this.observationCollector = observationCollector == null
                ? ReliableMessageObservationCollector.NO_OP
                : observationCollector;
    }

    public CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message) {
        ReliableMessage<?> normalized = normalizer.normalize(message);
        ReliableMessageObservationHandle observationHandle = observationCollector.startSend(buildSendObservationContext("async", normalized));
        Instant requestTime = Instant.now();
        String params = normalized.toString();
        try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
            producerLogStore.saveProcessingRecord(recordFactory.buildProcessingRecord(normalized));
            producerLogStore.saveRequestLog(recordFactory.buildAcceptedRequestLog(normalized, "sendAsync", requestTime, 0, params));
        }
        return dispatch(normalized, false, observationHandle);
    }

    public ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout) {
        ReliableMessage<?> normalized = normalizer.normalize(message);
        ReliableMessageObservationHandle observationHandle = observationCollector.startSend(buildSendObservationContext("sync", normalized));
        Instant requestTime = Instant.now();
        String params = normalized.toString();
        try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
            producerLogStore.saveProcessingRecord(recordFactory.buildProcessingRecord(normalized));
        }
        try {
            ReliableMessageSendResult sendResult = dispatch(normalized, false, observationHandle).get(
                    (timeout == null ? defaultTimeout : timeout).toMillis(),
                    TimeUnit.MILLISECONDS
            );
            try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                if (sendResult.success()) {
                    producerLogStore.saveRequestLog(recordFactory.buildAcceptedRequestLog(
                            normalized,
                            "sendSync",
                            requestTime,
                            (int) Duration.between(requestTime, Instant.now()).toMillis(),
                            params
                    ));
                } else {
                    producerLogStore.saveRequestLog(recordFactory.buildFailedRequestLog(
                            normalized,
                            "sendSync",
                            requestTime,
                            (int) Duration.between(requestTime, Instant.now()).toMillis(),
                            params,
                            sendResult.message()
                    ));
                }
            }
            return sendResult;
        } catch (Exception exception) {
            try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                producerLogStore.saveRequestLog(recordFactory.buildFailedRequestLog(
                        normalized,
                        "sendSync",
                        requestTime,
                        (int) Duration.between(requestTime, Instant.now()).toMillis(),
                        params,
                        exception.getMessage()
                ));
            }
            throw new ReliableMessageSendException("同步发送消息失败", exception, true,
                    Map.of("digest", normalized.getDigest(), "topic", normalized.getTopic()));
        }
    }

    public CompletableFuture<ReliableMessageSendResult> resend(ProcessingMessageRecord processingRecord) {
        ReliableMessage<?> message = digestGenerator.deserialize(processingRecord.messageJson());
        ReliableMessage<?> normalized = normalizer.normalize(message).copyWithStatus(ReliableMessageStatus.COMPENSATE);
        ReliableMessageObservationHandle observationHandle = observationCollector.startSend(buildSendObservationContext("compensation", normalized));
        return dispatch(normalized, true, observationHandle);
    }

    private CompletableFuture<ReliableMessageSendResult> dispatch(ReliableMessage<?> normalized,
                                                                  boolean compensationMode,
                                                                  ReliableMessageObservationHandle observationHandle) {
        return transportSender.send(normalized).handle((transportSendResult, throwable) -> {
            try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                if (throwable == null) {
                    handleSendSuccess(normalized, transportSendResult);
                    observationHandle.stop("success", "0", null);
                    return ReliableMessageSendResult.success(normalized.getDigest(),
                            transportSendResult.partition(), transportSendResult.offset());
                }
                handleSendFailure(normalized, throwable, compensationMode);
                observationHandle.stop("fail", "reliable-message.send", throwable);
                return ReliableMessageSendResult.failure(normalized.getDigest(),
                        "reliable-message.send", throwable.getMessage());
            }
        });
    }

    private void handleSendSuccess(ReliableMessage<?> normalized, TransportSendResult sendResult) {
        producerLogStore.findProcessingRecord(normalized.getDigest()).ifPresent(record -> {
            ProcessingMessageRecord successRecord = record.withSendSuccess(sendResult.partition(), sendResult.offset());
            producerLogStore.updateProcessingRecord(successRecord);
            producerLogStore.saveArchivedRecord(recordFactory.buildArchivedRecord(successRecord));
            producerLogStore.deleteProcessingRecord(successRecord.id());
        });
    }

    private void handleSendFailure(ReliableMessage<?> normalized, Throwable throwable, boolean compensationMode) {
        producerLogStore.findProcessingRecord(normalized.getDigest()).ifPresent(record -> {
            ProcessingMessageRecord failedRecord = compensationMode
                    ? record.markFailed()
                    : record.withStatus(ReliableMessageStatus.FAIL);
            producerLogStore.updateProcessingRecord(failedRecord);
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
}
