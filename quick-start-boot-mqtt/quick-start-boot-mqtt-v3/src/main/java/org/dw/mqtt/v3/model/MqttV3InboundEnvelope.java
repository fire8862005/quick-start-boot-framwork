package org.dw.mqtt.v3.model;

import java.time.Instant;
import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT V3 入站报文。
 */
public record MqttV3InboundEnvelope(
        String clientId,
        String topic,
        byte[] payload,
        int qos,
        boolean retained,
        int messageId,
        Instant receivedAt) {

    public MqttV3InboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("消息主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("消息载荷不能为空");
        }
        MqttQosValidator.requireValid(qos);
        receivedAt = receivedAt == null ? Instant.now() : receivedAt;

    }
}
