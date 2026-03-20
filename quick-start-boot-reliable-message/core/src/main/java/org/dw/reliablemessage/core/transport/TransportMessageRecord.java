package org.dw.reliablemessage.core.transport;

/**
 * 传输层标准化消息记录。
 *
 * @param topic     主题
 * @param partition 分区
 * @param offset    偏移量
 * @param payload   原始载荷
 */
public record TransportMessageRecord(
        String topic,
        int partition,
        long offset,
        String payload
) {
}
