package org.dw.mqtt.v3.dispatch;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 入站分发服务。
 */
public class MqttV3InboundDispatchService {

    private final MqttV3ProtocolAdapterRegistry protocolAdapterRegistry;

    private final MqttV3ProtocolMessageHandlerRegistry handlerRegistry;

    private final List<MqttV3InboundInterceptor> interceptors;

    private final MqttV3InboundFailureHandler failureHandler;

    public MqttV3InboundDispatchService(MqttV3ProtocolAdapterRegistry protocolAdapterRegistry,
            MqttV3ProtocolMessageHandlerRegistry handlerRegistry, List<MqttV3InboundInterceptor> interceptors,
            MqttV3InboundFailureHandler failureHandler) {
        this.protocolAdapterRegistry = protocolAdapterRegistry;
        this.handlerRegistry = handlerRegistry;
        this.interceptors = interceptors.stream()
            .sorted(Comparator.comparingInt(MqttV3InboundInterceptor::getOrder))
            .toList();
        this.failureHandler = failureHandler;
    }

    public void dispatch(MqttV3InboundEnvelope envelope) {
        try {
            MqttV3InboundEnvelope current = applyInterceptors(envelope);
            MqttV3BusinessProtocolAdapter<?> adapter = protocolAdapterRegistry.route(current);
            Object payload = decode(adapter, current);
            handlePayload(payload, current);
        }
        catch (Exception exception) {
            failureHandler.handle(envelope, exception);
        }
    }

    private MqttV3InboundEnvelope applyInterceptors(MqttV3InboundEnvelope envelope) throws Exception {
        MqttV3InboundEnvelope current = envelope;
        for (MqttV3InboundInterceptor interceptor : interceptors) {
            if (interceptor.supports(current)) {
                current = interceptor.intercept(current);
                if (current == null) {
                    throw new IllegalStateException("MQTT V3 入站拦截器不能返回 null: " + interceptor.getClass().getName());
                }
            }
        }
        return current;
    }

    private Object decode(MqttV3BusinessProtocolAdapter<?> adapter, MqttV3InboundEnvelope envelope) {
        try {
            return Objects.requireNonNull(adapter.decode(envelope), "MQTT V3 协议解码结果不能为 null");
        }
        catch (RuntimeException runtimeException) {
            if (runtimeException instanceof MqttException) {
                throw runtimeException;
            }
            throw new MqttException("MQTT_V3_PROTOCOL_DECODE_ERROR", MqttExceptionCategory.PROTOCOL, false,
                    "MQTT V3 业务协议解码失败", runtimeException, Map.of("topic", envelope.topic()));
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void handlePayload(Object payload, MqttV3InboundEnvelope envelope) {
        MqttV3ProtocolMessageHandler<T> handler = (MqttV3ProtocolMessageHandler<T>) handlerRegistry
            .getRequired(payload.getClass());
        try {
            handler.handle((T) payload, envelope);
        }
        catch (MqttException exception) {
            throw exception;
        }
        catch (Exception exception) {
            throw new MqttException("MQTT_V3_BUSINESS_HANDLER_ERROR", MqttExceptionCategory.BUSINESS, false,
                    "MQTT V3 业务处理器执行失败", exception, Map.of("topic", envelope.topic()));
        }
    }

}
