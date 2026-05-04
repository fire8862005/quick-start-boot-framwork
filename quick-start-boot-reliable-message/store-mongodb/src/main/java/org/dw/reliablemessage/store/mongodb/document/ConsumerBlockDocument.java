package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费分区阻断文档。
 */
@Document(ReliableMessageCollections.CONSUMER_BLOCK_LOG)
@CompoundIndexes({
        @CompoundIndex(name = "idx_rm_consumer_block_partition_state", def = "{'listenerId': 1, 'groupId': 1, 'topic': 1, 'partition': 1, 'state': 1, 'offset': 1}"),
        @CompoundIndex(name = "idx_rm_consumer_block_claim_state", def = "{'claimId': 1, 'state': 1}"),
        @CompoundIndex(name = "idx_rm_consumer_block_retry_state", def = "{'retryId': 1, 'state': 1}")
})
public record ConsumerBlockDocument(
        @Id String id,
        String claimId,
        String retryId,
        String listenerId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String messageKey,
        String digest,
        String messageId,
        String failureCode,
        String failureReason,
        ConsumerBlockState state,
        Instant createdAt,
        Instant updatedAt
) {

    public static ConsumerBlockDocument fromRecord(ConsumerBlockRecord record) {
        return new ConsumerBlockDocument(
                record.id(),
                record.claimId(),
                record.retryId(),
                record.listenerId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.messageKey(),
                record.digest(),
                record.messageId(),
                record.failureCode(),
                record.failureReason(),
                record.state(),
                record.createdAt(),
                record.updatedAt()
        );
    }

    public ConsumerBlockRecord toRecord() {
        return new ConsumerBlockRecord(
                id,
                claimId,
                retryId,
                listenerId,
                topic,
                partition,
                groupId,
                offset,
                messageKey,
                digest,
                messageId,
                failureCode,
                failureReason,
                state,
                createdAt,
                updatedAt
        );
    }
}
