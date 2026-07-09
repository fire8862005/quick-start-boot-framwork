package org.dw.mqtt.v5.model;

/**
 * MQTT v5 发布结果。
 */
public record MqttV5PublishResult(String topic, int qos, boolean retained, int messageId, MqttV5Properties properties) {

    public MqttV5PublishResult {
        properties = properties == null ? MqttV5Properties.empty() : properties;
    }
}
