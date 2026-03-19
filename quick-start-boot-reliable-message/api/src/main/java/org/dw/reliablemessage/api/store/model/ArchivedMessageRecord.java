package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;

/**
 * 已归档消息记录。
 */
public record ArchivedMessageRecord(
        String id,
        String businessDigest,
        String messageId,
        String sourceMessageId,
        String topic,
        Integer partition,
        Long offset,
        String sourceHost,
        String type,
        String subtype,
        String messageKey,
        boolean dead,
        ReliableMessageStatus status,
        String messageJson,
        Instant updatedAt,
        Instant createdAt
) {
}
