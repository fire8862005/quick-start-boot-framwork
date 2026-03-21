package org.dw.reliablemessage.core.transport;

/**
 * 传输层消费位置。
 * <p>
 * Kafka 使用数值 offset，Pulsar 这类 MQ 使用字符串游标，因此这里同时保留两种表达。
 *
 * @param offset 数值 offset；不适用时可为空
 * @param cursor provider-specific 游标；不适用时可为空
 */
public record TransportConsumerPosition(
        Long offset,
        String cursor
) {
}
