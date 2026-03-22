package org.dw.reliablemessage.core.transport;

import java.util.Map;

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
}
