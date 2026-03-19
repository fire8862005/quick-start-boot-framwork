package org.dw.reliablemessage.api.model;

import java.io.Serializable;

/**
 * 发送结果。
 *
 * @param success   是否成功
 * @param code      结果码
 * @param message   结果说明
 * @param digest    消息摘要
 * @param partition Kafka 分区
 * @param offset    Kafka 偏移量
 */
public record ReliableMessageSendResult(
        boolean success,
        String code,
        String message,
        String digest,
        Integer partition,
        Long offset
) implements Serializable {

    public static ReliableMessageSendResult accepted(String digest) {
        return new ReliableMessageSendResult(true, "0", "消息已受理", digest, null, null);
    }

    public static ReliableMessageSendResult success(String digest, Integer partition, Long offset) {
        return new ReliableMessageSendResult(true, "0", "消息发送成功", digest, partition, offset);
    }

    public static ReliableMessageSendResult failure(String digest, String code, String message) {
        return new ReliableMessageSendResult(false, code, message, digest, null, null);
    }
}
