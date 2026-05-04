package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费去重文档。
 */
@Document(ReliableMessageCollections.CONSUMER_LOG)
@CompoundIndexes({
        @CompoundIndex(name = "idx_rm_consumer_log_state_updatedAt", def = "{'state': 1, 'updatedAt': 1}")
})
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
        String claimOwner,
        ConsumerRetryDocument pendingRetryRecord,
        ConsumerBlockDocument pendingBlockRecord
) {

    public ConsumerMessageDocument {
        claimOwner = claimOwner == null ? "" : claimOwner;
    }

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
                record.claimOwner(),
                null,
                null
        );
    }

    public static ConsumerMessageDocument fromRecord(ConsumerMessageRecord record,
                                                     ConsumerRetryRecord pendingRetryRecord,
                                                     ConsumerBlockRecord pendingBlockRecord) {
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
                record.claimOwner(),
                pendingRetryRecord == null ? null : ConsumerRetryDocument.fromRecord(pendingRetryRecord),
                pendingBlockRecord == null ? null : ConsumerBlockDocument.fromRecord(pendingBlockRecord)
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

    public ConsumerRetryRecord pendingRetryRecordValue() {
        return pendingRetryRecord == null ? null : pendingRetryRecord.toRecord();
    }

    public ConsumerBlockRecord pendingBlockRecordValue() {
        return pendingBlockRecord == null ? null : pendingBlockRecord.toRecord();
    }
}
