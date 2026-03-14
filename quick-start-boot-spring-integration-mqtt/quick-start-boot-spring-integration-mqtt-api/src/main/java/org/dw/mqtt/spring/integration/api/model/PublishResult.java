package org.dw.mqtt.spring.integration.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 发布结果。
 *
 * @param topic      实际发布主题
 * @param qos        实际 QoS
 * @param retained   是否保留
 * @param messageId  消息标识
 * @param metadata   发布元数据
 */
public record PublishResult(
        String topic,
        int qos,
        boolean retained,
        int messageId,
        Map<String, Object> metadata) {

    public PublishResult {
        metadata = metadata == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(metadata));
    }
}
