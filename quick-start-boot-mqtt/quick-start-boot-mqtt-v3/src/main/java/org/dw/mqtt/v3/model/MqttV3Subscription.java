package org.dw.mqtt.v3.model;

import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT v3 订阅声明。
 */
public record MqttV3Subscription(String topic, int qos) {

    public MqttV3Subscription {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("订阅主题不能为空");
        }
        MqttQosValidator.requireValid(qos);
    }
}
