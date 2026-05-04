package org.dw.reliablemessage.core.transport;

import java.util.Map;

import quick.start.boot.core.attribute.AttributeKey;

/**
 * 传输层标准化消息记录。
 *
 * @param topic     主题
 * @param partition 分区
 * @param offset    数值偏移量；不适用时可为空
 * @param cursor    provider-specific 游标；不适用时可为空
 * @param payload   原始载荷
 * @param attributes provider-neutral 元数据；用于透传 trace header/property 等字段
 */
public record TransportMessageRecord(
        String topic,
        int partition,
        Long offset,
        String cursor,
        String payload,
        Map<String, String> attributes
) {

    public TransportMessageRecord {
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    /**
     * 使用框架统一属性键读取传输元数据。
     * <p>
     * 传输层最终仍需要写入 MQ 原生 header/property，因此底层保存为字符串 Map；这里把 key 的
     * 命名和类型校验收敛到 {@link AttributeKey}，避免消费侧散落裸字符串访问。
     *
     * @param key 属性键
     * @param <T> 值类型
     * @return 属性值，不存在时返回 null
     */
    public <T> T getAttribute(AttributeKey<T> key) {
        return key.cast(this.attributes.get(key.name()));
    }
}
