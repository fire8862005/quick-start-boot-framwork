package org.dw.mqtt.v3.api;

/**
 * MQTT v3 业务协议发送请求。
 */
public record MqttV3ProtocolSendRequest<T>(
        String protocolId,
        T payload,
        String topicOverride,
        Integer qosOverride,
        Boolean retainedOverride) {

    public MqttV3ProtocolSendRequest {
        if (protocolId == null || protocolId.isBlank()) {
            throw new IllegalArgumentException("协议标识不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("业务载荷不能为空");
        }
    }

    public static <T> MqttV3ProtocolSendRequest<T> of(String protocolId, T payload) {
        return new MqttV3ProtocolSendRequest<>(protocolId, payload, null, null, null);
    }
}
