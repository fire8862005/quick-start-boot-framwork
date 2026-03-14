package org.dw.mqtt.spring.integration.dispatch;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;

/**
 * 业务消息处理器注册表。
 */
public class ProtocolMessageHandlerRegistry {

    private final Map<Class<?>, ProtocolMessageHandler<?>> handlersByType;

    public ProtocolMessageHandlerRegistry(Collection<ProtocolMessageHandler<?>> handlers) {
        Map<Class<?>, ProtocolMessageHandler<?>> tmp = new LinkedHashMap<>();
        for (ProtocolMessageHandler<?> handler : handlers) {
            Class<?> payloadType = handler.payloadType();
            ProtocolMessageHandler<?> existing = tmp.putIfAbsent(payloadType, handler);
            if (existing != null && existing != handler) {
                throw new MqttConfigurationException("检测到重复的业务消息处理器类型: " + payloadType.getName(),
                        null,
                        Map.of("payloadType", payloadType.getName(),
                                "existing", existing.getClass().getName(),
                                "incoming", handler.getClass().getName()));
            }
        }
        this.handlersByType = Map.copyOf(tmp);
    }

    /**
     * 获取处理器数量。
     */
    public int size() {
        return handlersByType.size();
    }

    /**
     * 查找与消息类型兼容的唯一处理器。
     */
    public ProtocolMessageHandler<?> getRequired(Class<?> payloadType) {
        ProtocolMessageHandler<?> exact = handlersByType.get(payloadType);
        if (exact != null) {
            return exact;
        }
        ProtocolMessageHandler<?> matched = null;
        for (Map.Entry<Class<?>, ProtocolMessageHandler<?>> entry : handlersByType.entrySet()) {
            if (!entry.getKey().isAssignableFrom(payloadType)) {
                continue;
            }
            if (matched != null) {
                throw new MqttConfigurationException("检测到多个兼容的业务消息处理器",
                        null,
                        Map.of("payloadType", payloadType.getName()));
            }
            matched = entry.getValue();
        }
        if (matched == null) {
            throw new MqttConfigurationException("未找到业务消息处理器: " + payloadType.getName(),
                    null,
                    Map.of("payloadType", payloadType.getName()));
        }
        return matched;
    }
}
