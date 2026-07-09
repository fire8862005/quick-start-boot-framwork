package org.dw.mqtt.v3.dispatch;

import java.util.Map;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3PublishResult;

/**
 * MQTT V3 业务协议发送入口。
 */
public class MqttV3ProtocolGateway {
    private final MqttV3ProtocolAdapterRegistry protocolAdapterRegistry;
    private final MqttV3RawClient rawClient;

    public MqttV3ProtocolGateway(MqttV3ProtocolAdapterRegistry protocolAdapterRegistry, MqttV3RawClient rawClient) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.rawClient = rawClient;
    }

    public <T> MqttV3PublishResult send(MqttV3ProtocolSendRequest<T> request) {
        MqttV3BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.getRequired(request.protocolId());
        return rawClient.publish(encode(adapter, request));
    }

    public <T> MqttV3PublishResult send(String protocolId, T payload) {
        return send(MqttV3ProtocolSendRequest.of(protocolId, payload));
    }

    @SuppressWarnings("unchecked")
    private <T> MqttV3OutboundEnvelope encode(MqttV3BusinessProtocolAdapter<?> adapter, MqttV3ProtocolSendRequest<T> request) {
        try {
            return ((MqttV3BusinessProtocolAdapter<T>) adapter).encode(request);
        } catch (RuntimeException runtimeException) {
            if (runtimeException instanceof MqttException) {
                throw runtimeException;
            }
            throw new MqttException("MQTT_V3_PROTOCOL_ENCODE_ERROR",
                    MqttExceptionCategory.PROTOCOL,
                    false,
                    "MQTT V3 业务协议编码失败",
                    runtimeException,
                    Map.of("protocolId", request.protocolId()));
        }
    }
}
