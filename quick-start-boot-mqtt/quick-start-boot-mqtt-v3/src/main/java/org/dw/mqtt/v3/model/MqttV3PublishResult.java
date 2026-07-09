package org.dw.mqtt.v3.model;

/**
 * MQTT v3 发布结果。
 */
public record MqttV3PublishResult(String topic, int qos, boolean retained, int messageId) {
}
