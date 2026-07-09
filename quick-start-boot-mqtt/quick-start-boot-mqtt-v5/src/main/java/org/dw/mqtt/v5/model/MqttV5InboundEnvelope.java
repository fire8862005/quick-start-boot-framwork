package org.dw.mqtt.v5.model;

import java.time.Instant;
import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT V5 入站报文。
 */
public record MqttV5InboundEnvelope(
        String clientId,
        String topic,
        byte[] payload,
        int qos,
        boolean retained,
        int messageId,
        Instant receivedAt, MqttV5Properties properties) {

    public MqttV5InboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("消息主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("消息载荷不能为空");
        }
        MqttQosValidator.requireValid(qos);
        receivedAt = receivedAt == null ? Instant.now() : receivedAt;
        properties = properties == null ? MqttV5Properties.empty() : properties;
    }
}
