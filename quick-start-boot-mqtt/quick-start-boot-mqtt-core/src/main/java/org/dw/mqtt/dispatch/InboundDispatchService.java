package org.dw.mqtt.dispatch;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.exception.BusinessHandlerException;
import org.dw.mqtt.exception.ProtocolDecodeException;

/**
 * 统一入站分发服务。
 * <p>
 * 每条入站 MQTT 报文都会经过固定四步：
 * 1. 拦截器链
 * 2. 协议适配器路由
 * 3. 业务对象解码
 * 4. 业务处理器调用
 * 任意阶段抛出的异常最终都会交给 {@link InboundFailureHandler} 统一处理。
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
            // 先做日志、白名单、限流等通用校验，再决定该报文属于哪个协议。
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
                // 入站链路必须始终有一份有效 envelope 往下游传递，
                // 因而不允许任何拦截器通过返回 null 来“悄悄吞消息”。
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
            if (runtimeException instanceof org.dw.mqtt.exception.MqttException) {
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
            // 在交给业务处理器前补入 protocolId，方便日志、审计和失败事件统一拿到协议维度信息。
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
