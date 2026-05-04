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
        Instant createdAt,
        String state,
        Instant updatedAt,
        String claimOwner
) {

    public ConsumerMessageRecord(String id,
                                 String digest,
                                 String messageId,
                                 String topic,
                                 Integer partition,
                                 String groupId,
                                 Long offset,
                                 String messageKey,
                                 Instant createdAt,
                                 String state,
                                 Instant updatedAt) {
        this(id, digest, messageId, topic, partition, groupId, offset, messageKey,
                createdAt, state, updatedAt, "");
    }

    public ConsumerMessageRecord(String id,
                                 String digest,
                                 String messageId,
                                 String topic,
                                 Integer partition,
                                 String groupId,
                                 Long offset,
                                 String messageKey,
                                 Instant createdAt) {
        this(id, digest, messageId, topic, partition, groupId, offset, messageKey,
                createdAt, ConsumerMessageState.PROCESSING.name(), createdAt, "");
    }

    public ConsumerMessageRecord withState(ConsumerMessageState newState) {
        return new ConsumerMessageRecord(
                id,
                digest,
                messageId,
                topic,
                partition,
                groupId,
                offset,
                messageKey,
                createdAt,
                newState.name(),
                Instant.now(),
                claimOwner
        );
    }

    public ConsumerMessageRecord withClaimOwner(String newClaimOwner) {
        return new ConsumerMessageRecord(
                id,
                digest,
                messageId,
                topic,
                partition,
                groupId,
                offset,
                messageKey,
                createdAt,
                state,
                updatedAt,
                newClaimOwner == null ? "" : newClaimOwner
        );
    }
}
