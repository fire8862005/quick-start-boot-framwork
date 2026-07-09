package org.dw.mqtt.v5.api;

import org.dw.mqtt.v5.model.MqttV5Properties;

/**
 * MQTT v5 业务协议发送请求。
 */
public record MqttV5ProtocolSendRequest<T>(
        String protocolId,
        T payload,
        String topicOverride,
        Integer qosOverride,
        Boolean retainedOverride,
        MqttV5Properties properties) {

    public MqttV5ProtocolSendRequest {
        if (protocolId == null || protocolId.isBlank()) {
            throw new IllegalArgumentException("协议标识不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("业务载荷不能为空");
        }
        properties = properties == null ? MqttV5Properties.empty() : properties;
    }

    public static <T> MqttV5ProtocolSendRequest<T> of(String protocolId, T payload) {
        return new MqttV5ProtocolSendRequest<>(protocolId, payload, null, null, null, MqttV5Properties.empty());
    }
}
