package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;
import java.util.Map;

import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费应用侧重试文档。
 */
@Document(ReliableMessageCollections.CONSUMER_RETRY_LOG)
@CompoundIndexes({
        @CompoundIndex(name = "idx_rm_consumer_retry_state_nextRetryAt", def = "{'state': 1, 'nextRetryAt': 1}"),
        @CompoundIndex(name = "idx_rm_consumer_retry_claim_state", def = "{'claimId': 1, 'state': 1}"),
        @CompoundIndex(name = "idx_rm_consumer_retry_listener_state_nextRetryAt", def = "{'listenerId': 1, 'state': 1, 'nextRetryAt': 1}")
})
public record ConsumerRetryDocument(
        @Id String id,
        String claimId,
        String listenerId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String messageKey,
        String digest,
        String messageId,
        String payload,
        Map<String, String> headers,
        int attempt,
        int maxAttempts,
        Instant nextRetryAt,
        String lastFailureCode,
        String lastFailureReason,
        ConsumerRetryState state,
        String claimOwner,
        Instant claimOwnerUpdatedAt,
        Instant createdAt,
        Instant updatedAt
) {

    public static ConsumerRetryDocument fromRecord(ConsumerRetryRecord record) {
        return new ConsumerRetryDocument(
                record.id(),
                record.claimId(),
                record.listenerId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.messageKey(),
                record.digest(),
                record.messageId(),
                record.payload(),
                record.headers(),
                record.attempt(),
                record.maxAttempts(),
                record.nextRetryAt(),
                record.lastFailureCode(),
                record.lastFailureReason(),
                record.state(),
                record.claimOwner(),
                record.claimOwnerUpdatedAt(),
                record.createdAt(),
                record.updatedAt()
        );
    }

    public ConsumerRetryRecord toRecord() {
        return new ConsumerRetryRecord(
                id,
                claimId,
                listenerId,
                topic,
                partition,
                groupId,
                offset,
                messageKey,
                digest,
                messageId,
                payload,
                headers,
                attempt,
                maxAttempts,
                nextRetryAt,
                lastFailureCode,
                lastFailureReason,
                state,
                claimOwner,
                claimOwnerUpdatedAt,
                createdAt,
                updatedAt
        );
    }
}
