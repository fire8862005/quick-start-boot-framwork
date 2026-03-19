package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费去重记录。
 */
public record ConsumerMessageRecord(
        String id,
        String digest,
        String messageId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String messageKey,
        Instant createdAt
) {
}
