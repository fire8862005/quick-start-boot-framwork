package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费提交账本文档。
 */
@Document(ReliableMessageCollections.CONSUMER_COMMIT_LOG)
@CompoundIndexes({
        @CompoundIndex(name = "idx_rm_consumer_commit_tpg_state_offset", def = "{'topic': 1, 'partition': 1, 'groupId': 1, 'state': 1, 'offset': -1}"),
        @CompoundIndex(name = "idx_rm_consumer_commit_tpg_state_ackedAt", def = "{'topic': 1, 'partition': 1, 'groupId': 1, 'state': 1, 'ackedAt': -1, 'updatedAt': -1}"),
        @CompoundIndex(name = "idx_rm_consumer_commit_state_updatedAt", def = "{'state': 1, 'updatedAt': 1}")
})
public record ConsumerCommitDocument(
        @Id String id,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String cursor,
        ConsumerCommitState state,
        Instant createdAt,
        Instant updatedAt,
        Instant ackedAt,
        Instant offsetSavedAt
) {

    public static ConsumerCommitDocument fromRecord(ConsumerCommitRecord record) {
        return new ConsumerCommitDocument(
                record.id(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.cursor(),
                record.state(),
                record.createdAt(),
                record.updatedAt(),
                record.ackedAt(),
                record.offsetSavedAt()
        );
    }

    public ConsumerCommitRecord toRecord() {
        return new ConsumerCommitRecord(
                id,
                topic,
                partition,
                groupId,
                offset,
                cursor,
                state,
                createdAt,
                updatedAt,
                ackedAt,
                offsetSavedAt
        );
    }
}
