package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费偏移量记录。
 */
public record ConsumerOffsetRecord(
        String id,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String cursor,
        Instant updatedAt,
        Instant createdAt
) {
}
