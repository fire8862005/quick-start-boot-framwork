package org.dw.mqtt.spring.integration.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一出站 MQTT 报文。
 *
 * @param topic      发布主题
 * @param payload    发布载荷
 * @param qos        QoS 级别
 * @param retained   是否保留消息
 * @param properties 扩展属性
 */
public record MqttOutboundEnvelope(
        String topic,
        byte[] payload,
        int qos,
        boolean retained,
        Map<String, Object> properties) {

    public MqttOutboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("发布主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("发布载荷不能为空");
        }
        if (qos < 0 || qos > 2) {
            throw new IllegalArgumentException("QoS 级别必须在 0 到 2 之间");
        }
        properties = properties == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(properties));
    }

    /**
     * 快速创建二进制出站报文。
     */
    public static MqttOutboundEnvelope of(String topic, byte[] payload, int qos, boolean retained) {
        return new MqttOutboundEnvelope(topic, payload, qos, retained, Map.of());
    }
}
