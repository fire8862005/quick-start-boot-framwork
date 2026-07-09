package org.dw.mqtt.v3.model;

import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT v3 出站报文，只表达 MQTT 3.1.1 原生发布能力。
 */
public record MqttV3OutboundEnvelope(String topic, byte[] payload, int qos, boolean retained) {

    public MqttV3OutboundEnvelope {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("发布主题不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("发布载荷不能为空");
        }
        MqttQosValidator.requireValid(qos);
    }
}
