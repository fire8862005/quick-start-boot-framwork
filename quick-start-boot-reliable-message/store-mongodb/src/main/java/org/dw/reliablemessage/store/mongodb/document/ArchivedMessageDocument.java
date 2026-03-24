package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 归档消息文档。
 */
@Document(ReliableMessageCollections.ARCHIVED_LOG)
public record ArchivedMessageDocument(
        @Id String id,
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

    public static ArchivedMessageDocument fromRecord(ArchivedMessageRecord record) {
        return new ArchivedMessageDocument(
                record.id(),
                record.businessDigest(),
                record.messageId(),
                record.sourceMessageId(),
                record.topic(),
                record.partition(),
                record.offset(),
                record.sourceHost(),
                record.type(),
                record.subtype(),
                record.messageKey(),
                record.dead(),
                record.status(),
                record.messageJson(),
                record.updatedAt(),
                record.createdAt()
        );
    }

    public ArchivedMessageRecord toRecord() {
        return new ArchivedMessageRecord(
                id,
                businessDigest,
                messageId,
                sourceMessageId,
                topic,
                partition,
                offset,
                sourceHost,
                type,
                subtype,
                messageKey,
                dead,
                status,
                messageJson,
                updatedAt,
                createdAt
        );
    }
}
