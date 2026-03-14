package org.dw.mqtt.spring.integration.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务协议发送请求。
 *
 * @param protocolId   协议标识
 * @param payload      业务载荷
 * @param topicOverride 主题覆盖
 * @param qosOverride   QoS 覆盖
 * @param retainedOverride retain 覆盖
 * @param attributes   附加属性
 * @param <T>          业务载荷类型
 */
public record ProtocolSendRequest<T>(
        String protocolId,
        T payload,
        String topicOverride,
        Integer qosOverride,
        Boolean retainedOverride,
        Map<String, Object> attributes) {

    public ProtocolSendRequest {
        if (protocolId == null || protocolId.isBlank()) {
            throw new IllegalArgumentException("协议标识不能为空");
        }
        if (payload == null) {
            throw new IllegalArgumentException("业务载荷不能为空");
        }
        attributes = attributes == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(attributes));
    }

    /**
     * 创建最小发送请求。
     */
    public static <T> ProtocolSendRequest<T> of(String protocolId, T payload) {
        return new ProtocolSendRequest<>(protocolId, payload, null, null, null, Map.of());
    }
}
