package org.dw.mqtt.v5.model;

import java.util.List;

/**
 * MQTT v5 强类型扩展属性。
 */
public record MqttV5Properties(
        List<MqttV5UserProperty> userProperties,
        String responseTopic,
        byte[] correlationData,
        String contentType,
        Integer payloadFormatIndicator,
        Long messageExpiryIntervalSeconds) {

    public MqttV5Properties {
        userProperties = userProperties == null ? List.of() : List.copyOf(userProperties);
    }

    public static MqttV5Properties empty() {
        return new MqttV5Properties(List.of(), null, null, null, null, null);
    }
}
