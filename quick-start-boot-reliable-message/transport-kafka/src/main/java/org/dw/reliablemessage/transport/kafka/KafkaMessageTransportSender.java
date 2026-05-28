package org.dw.reliablemessage.transport.kafka;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.kafka.api.hook.KafkaProducerRecordHook;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

/**
 * Kafka 发送实现。
 */
public class KafkaMessageTransportSender implements MessageTransportSender {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final List<KafkaProducerRecordHook> hooks;
    private final ReliableMessageTraceContextBridge traceContextBridge;

    public KafkaMessageTransportSender(KafkaTemplate<String, String> kafkaTemplate,
                                       ReliableMessageDigestGenerator digestGenerator,
                                       List<KafkaProducerRecordHook> hooks,
                                       ReliableMessageTraceContextBridge traceContextBridge) {
        this.kafkaTemplate = kafkaTemplate;
        this.digestGenerator = digestGenerator;
        this.hooks = hooks;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP : traceContextBridge;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.KAFKA;
    }

    @Override
    public CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
        String key = message.getMessageKey() == null ? message.getHeader().messageId() : message.getMessageKey();
        String payload = digestGenerator.serialize(message);
        KafkaSendContextHolder.KafkaSendContext sendContext = KafkaSendContextHolder.get();
        Integer partition = sendContext == null ? null : sendContext.partition();
        ProducerRecord<String, String> record = partition != null
                ? new ProducerRecord<>(message.getTopic(), partition, key, payload)
                : new ProducerRecord<>(message.getTopic(), key, payload);
        String originalTopic = record.topic();
        Integer originalPartition = record.partition();
        String originalKey = record.key();
        String originalValue = record.value();
        for (KafkaProducerRecordHook hook : hooks) {
            hook.customize(record, message);
        }
        validateRecordInvariants(record, originalTopic, originalPartition, originalKey, originalValue);
        Map<String, String> effectiveHeaders = new LinkedHashMap<>();
        if (sendContext != null && sendContext.headers() != null) {
            effectiveHeaders.putAll(sendContext.headers());
        }
        effectiveHeaders.putAll(traceContextBridge.captureCurrentContext());
        applySpecHeaders(record, effectiveHeaders);
        // 统一在最后补框架 header，避免 Hook 误删后导致排障信息缺失。
        putHeader(record, ReliableMessageAttributeKeys.TYPE.name(), message.getType());
        putHeader(record, ReliableMessageAttributeKeys.SUBTYPE.name(), message.getSubtype());
        putHeader(record, ReliableMessageAttributeKeys.DIGEST.name(), message.getDigest());
        putHeader(record, ReliableMessageAttributeKeys.MESSAGE_ID.name(), message.getHeader() == null ? "" : message.getHeader().messageId());
        putHeader(record, ReliableMessageAttributeKeys.MESSAGE_KEY.name(), key);
        return kafkaTemplate.send(record)
                .thenApply(this::mapResult);
    }

    private void validateRecordInvariants(ProducerRecord<String, String> record,
                                          String originalTopic,
                                          Integer originalPartition,
                                          String originalKey,
                                          String originalValue) {
        if (!originalTopic.equals(record.topic())) {
            throw new IllegalStateException("KafkaProducerRecordHook 不允许修改 topic");
        }
        if ((originalPartition == null && record.partition() != null)
                || (originalPartition != null && !originalPartition.equals(record.partition()))) {
            throw new IllegalStateException("KafkaProducerRecordHook 不允许修改 partition");
        }
        if ((originalKey == null && record.key() != null)
                || (originalKey != null && !originalKey.equals(record.key()))) {
            throw new IllegalStateException("KafkaProducerRecordHook 不允许修改 key");
        }
        if ((originalValue == null && record.value() != null)
                || (originalValue != null && !originalValue.equals(record.value()))) {
            throw new IllegalStateException("KafkaProducerRecordHook 不允许修改 payload");
        }
    }

    private void applySpecHeaders(ProducerRecord<String, String> record, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        headers.forEach((name, value) -> putHeader(record, name, value));
    }

    private void putHeader(ProducerRecord<String, String> record, String name, String value) {
        record.headers().remove(name);
        record.headers().add(name, (value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private TransportSendResult mapResult(SendResult<String, String> sendResult) {
        return new TransportSendResult(
                sendResult.getRecordMetadata().topic(),
                sendResult.getRecordMetadata().partition(),
                sendResult.getRecordMetadata().offset()
        );
    }
}
