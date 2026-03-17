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
 * <p>
 * 业务侧只需要关心 `protocolId + payload`，这里负责把它路由到正确的协议适配器，
 * 编码成原始 MQTT 报文后再委托给底层传输客户端发送。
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
        // 统一协议发送和原始 publish 的分界点就在这里：
        // 进入 transport 前，所有业务对象都必须先被协议适配器编码成 MqttOutboundEnvelope。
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
            // 把业务协议编码错误统一转换成框架异常，避免 Jackson / IllegalArgumentException
            // 之类的底层异常类型直接泄露给业务调用方。
            throw new ProtocolEncodeException("业务协议编码失败",
                    runtimeException,
                    Map.of("protocolId", request.protocolId()));
        }
    }
}
