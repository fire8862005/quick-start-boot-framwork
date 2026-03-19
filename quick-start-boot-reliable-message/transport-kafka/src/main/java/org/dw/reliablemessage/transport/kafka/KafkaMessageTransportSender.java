package org.dw.reliablemessage.transport.kafka;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

/**
 * Kafka 发送实现。
 */
public class KafkaMessageTransportSender implements MessageTransportSender {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ReliableMessageDigestGenerator digestGenerator;

    public KafkaMessageTransportSender(KafkaTemplate<String, String> kafkaTemplate,
                                       ReliableMessageDigestGenerator digestGenerator) {
        this.kafkaTemplate = kafkaTemplate;
        this.digestGenerator = digestGenerator;
    }

    @Override
    public CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
        String key = message.getMessageKey() == null ? message.getHeader().messageId() : message.getMessageKey();
        String payload = digestGenerator.serialize(message);
        return kafkaTemplate.send(message.getTopic(), key, payload)
                .thenApply(this::mapResult);
    }

    private TransportSendResult mapResult(SendResult<String, String> sendResult) {
        return new TransportSendResult(
                sendResult.getRecordMetadata().topic(),
                sendResult.getRecordMetadata().partition(),
                sendResult.getRecordMetadata().offset()
        );
    }
}
