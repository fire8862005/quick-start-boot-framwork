package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费 offset 文档。
 */
@Document(ReliableMessageCollections.CONSUMER_OFFSET_LOG)
public record ConsumerOffsetDocument(
        @Id String id,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String cursor,
        Instant updatedAt,
        Instant createdAt
) {

    public static ConsumerOffsetDocument fromRecord(ConsumerOffsetRecord record) {
        return new ConsumerOffsetDocument(
                record.id(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.cursor(),
                record.updatedAt(),
                record.createdAt()
        );
    }

    public ConsumerOffsetRecord toRecord() {
        return new ConsumerOffsetRecord(
                id,
                topic,
                partition,
                groupId,
                offset,
                cursor,
                updatedAt,
                createdAt
        );
    }
}
