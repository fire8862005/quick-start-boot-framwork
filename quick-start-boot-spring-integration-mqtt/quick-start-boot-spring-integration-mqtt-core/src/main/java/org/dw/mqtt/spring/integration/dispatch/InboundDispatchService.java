package org.dw.mqtt.spring.integration.dispatch;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.api.spi.InboundInterceptor;
import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.exception.BusinessHandlerException;
import org.dw.mqtt.spring.integration.exception.ProtocolDecodeException;

/**
 * 统一入站分发服务。
 */
public class InboundDispatchService {

    private final ProtocolAdapterRegistry protocolAdapterRegistry;
    private final ProtocolMessageHandlerRegistry protocolMessageHandlerRegistry;
    private final List<InboundInterceptor> interceptors;
    private final InboundFailureHandler inboundFailureHandler;

    public InboundDispatchService(ProtocolAdapterRegistry protocolAdapterRegistry,
                                  ProtocolMessageHandlerRegistry protocolMessageHandlerRegistry,
                                  List<InboundInterceptor> interceptors,
                                  InboundFailureHandler inboundFailureHandler) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.protocolMessageHandlerRegistry = protocolMessageHandlerRegistry;
        this.interceptors = interceptors.stream()
                .sorted(Comparator.comparingInt(InboundInterceptor::getOrder))
                .toList();
        this.inboundFailureHandler = inboundFailureHandler;
    }

    /**
     * 处理入站 MQTT 报文。
     */
    public void dispatch(MqttInboundEnvelope envelope) {
        try {
            MqttInboundEnvelope current = applyInterceptors(envelope);
            BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.route(current);
            Object payload = decode(adapter, current);
            handlePayload(payload, current, adapter.protocolId());
        } catch (Throwable throwable) {
            inboundFailureHandler.handle(envelope, throwable);
        }
    }

    private MqttInboundEnvelope applyInterceptors(MqttInboundEnvelope envelope) throws Exception {
        MqttInboundEnvelope current = envelope;
        for (InboundInterceptor interceptor : interceptors) {
            if (!interceptor.supports(current)) {
                continue;
            }
            current = interceptor.intercept(current);
            if (current == null) {
                throw new IllegalStateException("入站拦截器不能返回 null: " + interceptor.getClass().getName());
            }
        }
        return current;
    }

    @SuppressWarnings("unchecked")
    private <T> Object decode(BusinessProtocolAdapter<?> adapter, MqttInboundEnvelope envelope) {
        try {
            return ((BusinessProtocolAdapter<T>) adapter).decode(envelope);
        } catch (RuntimeException runtimeException) {
            if (runtimeException instanceof org.dw.mqtt.spring.integration.exception.MqttException) {
                throw runtimeException;
            }
            throw new ProtocolDecodeException("业务协议解码失败",
                    runtimeException,
                    Map.of("protocolId", adapter.protocolId(), "topic", envelope.topic(), "clientId", envelope.clientId()));
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void handlePayload(Object payload, MqttInboundEnvelope envelope, String protocolId) {
        try {
            ProtocolMessageHandler<T> handler = (ProtocolMessageHandler<T>) protocolMessageHandlerRegistry.getRequired(payload.getClass());
            handler.handle((T) payload, envelope.withProperties(mergeProtocolId(envelope, protocolId)));
        } catch (Exception exception) {
            throw new BusinessHandlerException("业务处理器执行失败",
                    exception,
                    Map.of("protocolId", protocolId, "topic", envelope.topic(), "clientId", envelope.clientId()));
        }
    }

    private Map<String, Object> mergeProtocolId(MqttInboundEnvelope envelope, String protocolId) {
        java.util.LinkedHashMap<String, Object> merged = new java.util.LinkedHashMap<>(envelope.properties());
        merged.put("protocolId", protocolId);
        return merged;
    }
}
