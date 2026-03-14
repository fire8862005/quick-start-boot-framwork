package org.dw.mqtt.dispatch;

import java.util.Map;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.exception.ProtocolEncodeException;

/**
 * 默认统一协议发送出口。
 */
public class DefaultProtocolGateway implements ProtocolGateway {

    private final ProtocolAdapterRegistry protocolAdapterRegistry;
    private final MqttTransportClient mqttTransportClient;

    public DefaultProtocolGateway(ProtocolAdapterRegistry protocolAdapterRegistry,
                                  MqttTransportClient mqttTransportClient) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.mqttTransportClient = mqttTransportClient;
    }

    @Override
    public <T> PublishResult send(ProtocolSendRequest<T> request) {
        BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.getRequired(request.protocolId());
        MqttOutboundEnvelope outboundEnvelope = encode(adapter, request);
        return mqttTransportClient.publish(outboundEnvelope);
    }

    @SuppressWarnings("unchecked")
    private <T> MqttOutboundEnvelope encode(BusinessProtocolAdapter<?> adapter, ProtocolSendRequest<T> request) {
        try {
            return ((BusinessProtocolAdapter<T>) adapter).encode(request);
        } catch (RuntimeException runtimeException) {
            if (runtimeException instanceof org.dw.mqtt.exception.MqttException) {
                throw runtimeException;
            }
            throw new ProtocolEncodeException("业务协议编码失败",
                    runtimeException,
                    Map.of("protocolId", request.protocolId()));
        }
    }
}
