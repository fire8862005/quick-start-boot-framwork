package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 停车消息文档。
 */
@Document(ReliableMessageCollections.CONSUMER_PARKED_LOG)
@CompoundIndexes({
        @CompoundIndex(name = "idx_rm_consumer_parked_status_createdAt", def = "{'status': 1, 'createdAt': -1}"),
        @CompoundIndex(name = "idx_rm_consumer_parked_digest_status_createdAt", def = "{'digest': 1, 'status': 1, 'createdAt': -1}"),
        @CompoundIndex(name = "idx_rm_consumer_parked_listener_status_createdAt", def = "{'listenerId': 1, 'status': 1, 'createdAt': -1}"),
        @CompoundIndex(name = "idx_rm_consumer_parked_group_status_createdAt", def = "{'groupId': 1, 'status': 1, 'createdAt': -1}")
})
public record ConsumerParkedDocument(
        @Id String id,
        String claimId,
        String digest,
        String messageId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String listenerId,
        String messageKey,
        String type,
        String subtype,
        String code,
        String result,
        String messageJson,
        String traceParent,
        String traceState,
        String replayOwner,
        Instant replayStartedAt,
        ConsumerParkedStatus status,
        Instant replayedAt,
        Instant createdAt
) {

    public static ConsumerParkedDocument fromRecord(ConsumerParkedRecord record) {
        return new ConsumerParkedDocument(
                record.id(),
                record.claimId(),
                record.digest(),
                record.messageId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.listenerId(),
                record.messageKey(),
                record.type(),
                record.subtype(),
                record.code(),
                record.result(),
                record.messageJson(),
                record.traceParent(),
                record.traceState(),
                record.replayOwner(),
                record.replayStartedAt(),
                record.status(),
                record.replayedAt(),
                record.createdAt()
        );
    }

    public ConsumerParkedRecord toRecord() {
        return new ConsumerParkedRecord(
                id,
                claimId,
                digest,
                messageId,
                topic,
                partition,
                groupId,
                offset,
                listenerId,
                messageKey,
                type,
                subtype,
                code,
                result,
                messageJson,
                traceParent,
                traceState,
                replayOwner,
                replayStartedAt,
                status,
                replayedAt,
                createdAt
        );
    }
}
