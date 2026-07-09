package org.dw.mqtt.v5.dispatch;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;

/**
 * MQTT V5 业务处理器注册表。
 */
public class MqttV5ProtocolMessageHandlerRegistry {
    private final Map<Class<?>, MqttV5ProtocolMessageHandler<?>> handlersByType;

    public MqttV5ProtocolMessageHandlerRegistry(Collection<MqttV5ProtocolMessageHandler<?>> handlers) {
        Map<Class<?>, MqttV5ProtocolMessageHandler<?>> tmp = new LinkedHashMap<>();
        for (MqttV5ProtocolMessageHandler<?> handler : handlers) {
            Class<?> payloadType = handler.payloadType();
            MqttV5ProtocolMessageHandler<?> existing = tmp.putIfAbsent(payloadType, handler);
            if (existing != null && existing != handler) {
                throw new MqttConfigurationException("检测到重复的 MQTT V5 业务消息处理器类型: " + payloadType.getName(),
                        null,
                        Map.of("payloadType", payloadType.getName(), "existing", existing.getClass().getName(), "incoming", handler.getClass().getName()));
            }
        }
        this.handlersByType = Map.copyOf(tmp);
    }

    public MqttV5ProtocolMessageHandler<?> getRequired(Class<?> payloadType) {
        MqttV5ProtocolMessageHandler<?> exact = handlersByType.get(payloadType);
        if (exact != null) {
            return exact;
        }
        MqttV5ProtocolMessageHandler<?> matched = null;
        for (Map.Entry<Class<?>, MqttV5ProtocolMessageHandler<?>> entry : handlersByType.entrySet()) {
            if (!entry.getKey().isAssignableFrom(payloadType)) {
                continue;
            }
            if (matched != null) {
                throw new MqttConfigurationException("检测到多个兼容的 MQTT V5 业务消息处理器",
                        null,
                        Map.of("payloadType", payloadType.getName()));
            }
            matched = entry.getValue();
        }
        if (matched == null) {
            throw new MqttConfigurationException("未找到 MQTT V5 业务消息处理器: " + payloadType.getName(),
                    null,
                    Map.of("payloadType", payloadType.getName()));
        }
        return matched;
    }
}
