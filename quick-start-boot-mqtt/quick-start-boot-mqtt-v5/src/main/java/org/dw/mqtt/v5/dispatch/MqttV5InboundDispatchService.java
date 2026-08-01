package org.dw.mqtt.v5.dispatch;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 入站分发服务。
 */
public class MqttV5InboundDispatchService {

    private final MqttV5ProtocolAdapterRegistry protocolAdapterRegistry;

    private final MqttV5ProtocolMessageHandlerRegistry handlerRegistry;

    private final List<MqttV5InboundInterceptor> interceptors;

    private final MqttV5InboundFailureHandler failureHandler;

    public MqttV5InboundDispatchService(MqttV5ProtocolAdapterRegistry protocolAdapterRegistry,
            MqttV5ProtocolMessageHandlerRegistry handlerRegistry, List<MqttV5InboundInterceptor> interceptors,
            MqttV5InboundFailureHandler failureHandler) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.handlerRegistry = handlerRegistry;
        this.interceptors = interceptors.stream()
            .sorted(Comparator.comparingInt(MqttV5InboundInterceptor::getOrder))
            .toList();
        this.failureHandler = failureHandler;
    }

    public void dispatch(MqttV5InboundEnvelope envelope) {
        try {
            MqttV5InboundEnvelope current = applyInterceptors(envelope);
            MqttV5BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.route(current);
            Object payload = decode(adapter, current);
            handlePayload(payload, current);
        }
        catch (Throwable throwable) {
            failureHandler.handle(envelope, throwable);
        }
    }

    private MqttV5InboundEnvelope applyInterceptors(MqttV5InboundEnvelope envelope) throws Exception {
        MqttV5InboundEnvelope current = envelope;
        for (MqttV5InboundInterceptor interceptor : interceptors) {
            if (interceptor.supports(current)) {
                current = interceptor.intercept(current);
                if (current == null) {
                    throw new IllegalStateException("MQTT V5 入站拦截器不能返回 null: " + interceptor.getClass().getName());
                }
            }
        }
        return current;
    }

    @SuppressWarnings("unchecked")
    private <T> Object decode(MqttV5BusinessProtocolAdapter<?> adapter, MqttV5InboundEnvelope envelope) {
        try {
            return ((MqttV5BusinessProtocolAdapter<T>) adapter).decode(envelope);
        }
        catch (RuntimeException runtimeException) {
            if (runtimeException instanceof MqttException) {
                throw runtimeException;
            }
            throw new MqttException("MQTT_V5_PROTOCOL_DECODE_ERROR", MqttExceptionCategory.PROTOCOL, false,
                    "MQTT V5 业务协议解码失败", runtimeException, Map.of("topic", envelope.topic()));
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void handlePayload(Object payload, MqttV5InboundEnvelope envelope) {
        try {
            MqttV5ProtocolMessageHandler<T> handler = (MqttV5ProtocolMessageHandler<T>) handlerRegistry
                .getRequired(payload.getClass());
            handler.handle((T) payload, envelope);
        }
        catch (Exception exception) {
            throw new MqttException("MQTT_V5_BUSINESS_HANDLER_ERROR", MqttExceptionCategory.BUSINESS, false,
                    "MQTT V5 业务处理器执行失败", exception, Map.of("topic", envelope.topic()));
        }
    }

}
