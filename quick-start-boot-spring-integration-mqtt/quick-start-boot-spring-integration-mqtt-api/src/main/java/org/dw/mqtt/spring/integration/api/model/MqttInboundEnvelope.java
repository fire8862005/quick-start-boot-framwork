package org.dw.mqtt.spring.integration.api.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一入站 MQTT 报文。
 *
 * @param clientId   接收客户端标识
 * @param topic      消息主题
 * @param payload    消息载荷
 * @param qos        QoS 级别
 * @param retained   是否保留消息
 * @param messageId  消息标识
 * @param receivedAt 接收时间
 * @param properties 扩展属性
 */
public record MqttInboundEnvelope(
        String clientId,
        String topic,
        byte[] payload,
        int qos,
        boolean retained,
        int messageId,
        Instant receivedAt,
        Map<String, Object> properties) {

    public MqttInboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("消息主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("消息载荷不能为空");
        }
        if (qos < 0 || qos > 2) {
            throw new IllegalArgumentException("QoS 级别必须在 0 到 2 之间");
        }
        receivedAt = receivedAt == null ? Instant.now() : receivedAt;
        properties = properties == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(properties));
    }

    /**
     * 返回替换属性后的新报文。
     */
    public MqttInboundEnvelope withProperties(Map<String, Object> properties) {
        return new MqttInboundEnvelope(clientId, topic, payload, qos, retained, messageId, receivedAt, properties);
    }
}
