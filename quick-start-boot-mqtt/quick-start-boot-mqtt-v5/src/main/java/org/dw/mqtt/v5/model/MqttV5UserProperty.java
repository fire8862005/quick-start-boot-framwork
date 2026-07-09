package org.dw.mqtt.v5.model;

/**
 * MQTT v5 User Property。
 */
public record MqttV5UserProperty(String key, String value) {

    public MqttV5UserProperty {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("user property key 不能为空");
        }
        value = value == null ? "" : value;
    }
}
