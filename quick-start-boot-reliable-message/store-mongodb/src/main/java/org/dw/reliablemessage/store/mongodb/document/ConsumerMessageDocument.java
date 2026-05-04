package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费去重文档。
 */
@Document(ReliableMessageCollections.CONSUMER_LOG)
public record ConsumerMessageDocument(
        @Id String id,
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

    public static ConsumerMessageDocument fromRecord(ConsumerMessageRecord record) {
        return new ConsumerMessageDocument(
                record.id(),
                record.digest(),
                record.messageId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.messageKey(),
                record.createdAt(),
                record.state(),
                record.updatedAt(),
                record.claimOwner()
        );
    }

    public ConsumerMessageRecord toRecord() {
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
                claimOwner
        );
    }
}
