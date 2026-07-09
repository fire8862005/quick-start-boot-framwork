package org.dw.mqtt.v5.model;

import org.dw.mqtt.common.support.MqttQosValidator;

/**
 * MQTT v5 订阅声明。
 */
public record MqttV5Subscription(String topic, int qos) {

    public MqttV5Subscription {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("订阅主题不能为空");
        }
        MqttQosValidator.requireValid(qos);
    }
}
