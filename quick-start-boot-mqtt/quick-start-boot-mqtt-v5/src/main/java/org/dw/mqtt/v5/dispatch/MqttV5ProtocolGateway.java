package org.dw.mqtt.v5.dispatch;

import java.util.Map;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5PublishResult;

/**
 * MQTT V5 业务协议发送入口。
 */
public class MqttV5ProtocolGateway {
    private final MqttV5ProtocolAdapterRegistry protocolAdapterRegistry;
    private final MqttV5RawClient rawClient;

    public MqttV5ProtocolGateway(MqttV5ProtocolAdapterRegistry protocolAdapterRegistry, MqttV5RawClient rawClient) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.rawClient = rawClient;
    }

    public <T> MqttV5PublishResult send(MqttV5ProtocolSendRequest<T> request) {
        MqttV5BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.getRequired(request.protocolId());
        return rawClient.publish(encode(adapter, request));
    }

    public <T> MqttV5PublishResult send(String protocolId, T payload) {
        return send(MqttV5ProtocolSendRequest.of(protocolId, payload));
    }

    @SuppressWarnings("unchecked")
    private <T> MqttV5OutboundEnvelope encode(MqttV5BusinessProtocolAdapter<?> adapter, MqttV5ProtocolSendRequest<T> request) {
        try {
            return ((MqttV5BusinessProtocolAdapter<T>) adapter).encode(request);
        } catch (RuntimeException runtimeException) {
            if (runtimeException instanceof MqttException) {
                throw runtimeException;
            }
            throw new MqttException("MQTT_V5_PROTOCOL_ENCODE_ERROR",
                    MqttExceptionCategory.PROTOCOL,
                    false,
                    "MQTT V5 业务协议编码失败",
                    runtimeException,
                    Map.of("protocolId", request.protocolId()));
        }
    }
}
