package org.dw.reliablemessage.core.transport;

/**
 * 传输层标准化 topic-partition。
 *
 * @param topic     主题
 * @param partition 分区
 */
public record TransportTopicPartition(
        String topic,
        int partition
) {
}
