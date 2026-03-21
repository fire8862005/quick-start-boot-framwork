package org.dw.reliablemessage.core.transport;

/**
 * 传输层发送结果。
 *
 * @param topic     主题
 * @param partition 分区
 * @param offset    偏移量
 */
public record TransportSendResult(
        String topic,
        Integer partition,
        Long offset
) {
}
