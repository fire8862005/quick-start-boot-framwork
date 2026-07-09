package org.dw.mqtt.v3.dispatch;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;

/**
 * MQTT V3 业务处理器注册表。
 */
public class MqttV3ProtocolMessageHandlerRegistry {
    private final Map<Class<?>, MqttV3ProtocolMessageHandler<?>> handlersByType;

    public MqttV3ProtocolMessageHandlerRegistry(Collection<MqttV3ProtocolMessageHandler<?>> handlers) {
        Map<Class<?>, MqttV3ProtocolMessageHandler<?>> tmp = new LinkedHashMap<>();
        for (MqttV3ProtocolMessageHandler<?> handler : handlers) {
            Class<?> payloadType = handler.payloadType();
            MqttV3ProtocolMessageHandler<?> existing = tmp.putIfAbsent(payloadType, handler);
            if (existing != null && existing != handler) {
                throw new MqttConfigurationException("检测到重复的 MQTT V3 业务消息处理器类型: " + payloadType.getName(),
                        null,
                        Map.of("payloadType", payloadType.getName(), "existing", existing.getClass().getName(), "incoming", handler.getClass().getName()));
            }
        }
        this.handlersByType = Map.copyOf(tmp);
    }

    public MqttV3ProtocolMessageHandler<?> getRequired(Class<?> payloadType) {
        MqttV3ProtocolMessageHandler<?> exact = handlersByType.get(payloadType);
        if (exact != null) {
            return exact;
        }
        MqttV3ProtocolMessageHandler<?> matched = null;
        for (Map.Entry<Class<?>, MqttV3ProtocolMessageHandler<?>> entry : handlersByType.entrySet()) {
            if (!entry.getKey().isAssignableFrom(payloadType)) {
                continue;
            }
            if (matched != null) {
                throw new MqttConfigurationException("检测到多个兼容的 MQTT V3 业务消息处理器",
                        null,
                        Map.of("payloadType", payloadType.getName()));
            }
            matched = entry.getValue();
        }
        if (matched == null) {
            throw new MqttConfigurationException("未找到 MQTT V3 业务消息处理器: " + payloadType.getName(),
                    null,
                    Map.of("payloadType", payloadType.getName()));
        }
        return matched;
    }
}
