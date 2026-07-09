package org.dw.mqtt.v5.model;

import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT v5 出站报文，使用强类型 properties 表达 v5 扩展能力。
 */
public record MqttV5OutboundEnvelope(
        String topic,
        byte[] payload,
        int qos,
        boolean retained,
        MqttV5Properties properties) {

    public MqttV5OutboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("发布主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("发布载荷不能为空");
        }
        MqttQosValidator.requireValid(qos);
        properties = properties == null ? MqttV5Properties.empty() : properties;
    }
}
