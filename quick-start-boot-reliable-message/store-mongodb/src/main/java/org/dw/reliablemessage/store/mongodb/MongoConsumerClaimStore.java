package org.dw.reliablemessage.store.mongodb;

import java.time.*;
import java.util.*;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.port.*;
import org.dw.reliablemessage.api.store.model.*;
import org.dw.reliablemessage.store.mongodb.document.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * MongoDB 消费存储 Adapter。
 */
public class MongoConsumerClaimStore implements ConsumerClaimStore, ConsumerIdempotencyStore, ConsumerStorageAdapter {

    private final MongoTemplate mongoTemplate;

    public MongoConsumerClaimStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public String providerId() {
        return "mongo";
    }

    @Override
    public Set<ConsumerStorageCapability> capabilities() {
        return Set.of(ConsumerStorageCapability.CLAIM, ConsumerStorageCapability.IDEMPOTENCY);
    }

    @Override
    public boolean isConsumed(String digest, String topic, String group) {
        String id = digest + "-" + topic + "-" + group;
        return mongoTemplate.exists(
                Query.query(Criteria.where("_id").is(id).and("state").is(ConsumerMessageState.CONSUMED.name())),
                ConsumerMessageDocument.class);
    }

    @Override
    public ConsumerMessageClaimResult tryClaimConsumerMessageRecord(ConsumerMessageRecord record,
            Duration processingTimeout) {
        ConsumerMessageRecord processingRecord = toProcessingRecord(record);
        if (tryInsertClaim(processingRecord)) {
            return ConsumerMessageClaimResult.ACQUIRED;
        }
        return resolveExistingClaim(processingRecord, processingTimeout);
    }

    @Override
    public void saveConsumerMessageRecord(ConsumerMessageRecord record) {
        mongoTemplate.save(ConsumerMessageDocument.fromRecord(record));
    }

    @Override
    public void markConsumerMessageConsumed(String id) {
        UpdateResult updateResult = mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().set("state", ConsumerMessageState.CONSUMED.name()).set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class);
        if (updateResult.getMatchedCount() == 0) {
            throw new IllegalStateException("未找到可完成的消费 claim: " + id);
        }
    }

    @Override
    public boolean markConsumerMessageConsumed(String id, String claimOwner) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update().set("state", ConsumerMessageState.CONSUMED.name()).set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void markConsumerMessageFailed(String id) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().set("state", ConsumerMessageState.FAILED.name()).set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class);
    }

    @Override
    public boolean markConsumerMessageFailed(String id, String claimOwner) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update().set("state", ConsumerMessageState.FAILED.name()).set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean renewConsumerMessageClaim(String id, String claimOwner, Instant renewedAt) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update().set("updatedAt", renewedAt == null ? Instant.now() : renewedAt),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerMessageRetryWaiting(String id, String claimOwner, Instant waitingAt) {
        Instant now = waitingAt == null ? Instant.now() : waitingAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update().set("state", ConsumerMessageState.RETRY_WAITING.name()).set("updatedAt", now),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean isConsumerMessageRetryWaiting(String id) {
        return mongoTemplate.exists(retryWaitingQuery(id), ConsumerMessageDocument.class);
    }

    @Override
    public boolean isConsumerMessageRetryExhausted(String id) {
        return mongoTemplate.exists(stateQuery(id, ConsumerMessageState.RETRY_EXHAUSTED),
                ConsumerMessageDocument.class);
    }

    @Override
    public boolean markConsumerMessageConsumedAfterRetry(String id, Instant completedAt) {
        Instant now = completedAt == null ? Instant.now() : completedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(retryWaitingQuery(id),
                new Update().set("state", ConsumerMessageState.CONSUMED.name())
                    .set("updatedAt", now)
                    .unset("claimOwner"),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerMessageFailedAfterRetry(String id, Instant failedAt) {
        Instant now = failedAt == null ? Instant.now() : failedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(retryWaitingQuery(id),
                new Update().set("state", ConsumerMessageState.RETRY_EXHAUSTED.name())
                    .set("updatedAt", now)
                    .unset("claimOwner"),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean parkConsumerMessageRecordAfterRetry(String id, ConsumerMessageRecord record, Instant parkedAt) {
        Update update = buildParkedClaimUpdate(record).set("updatedAt", parkedAt == null ? Instant.now() : parkedAt)
            .unset("claimOwner");
        UpdateResult updateResult = mongoTemplate.updateFirst(retryWaitingQuery(id), update,
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void parkConsumerMessageRecord(ConsumerMessageRecord record) {
        ConsumerMessageDocument existing = mongoTemplate.findById(record.id(), ConsumerMessageDocument.class);
        if (existing == null) {
            mongoTemplate.save(ConsumerMessageDocument.fromRecord(record.withState(ConsumerMessageState.PARKED)));
            return;
        }
        ConsumerMessageRecord existingRecord = existing.toRecord();
        ConsumerMessageState state = ConsumerMessageState.from(existingRecord.state());
        if (state == ConsumerMessageState.CONSUMED) {
            throw new IllegalStateException("已消费完成的 claim 不允许再进入停车场: " + record.id());
        }
        if (state == ConsumerMessageState.PARKED) {
            mongoTemplate.save(ConsumerMessageDocument
                .fromRecord(mergeState(existingRecord, record, ConsumerMessageState.PARKED)));
            return;
        }
        mongoTemplate
            .save(ConsumerMessageDocument.fromRecord(mergeState(existingRecord, record, ConsumerMessageState.PARKED)));
    }

    @Override
    public void deleteConsumerMessageRecord(String id) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(id)), ConsumerMessageDocument.class);
    }

    @Override
    public boolean parkConsumerMessageRecord(String id, String claimOwner, ConsumerMessageRecord record) {
        Update update = buildParkedClaimUpdate(record);
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING), update, ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    private boolean tryInsertClaim(ConsumerMessageRecord record) {
        try {
            mongoTemplate.insert(ConsumerMessageDocument.fromRecord(record));
            return true;
        }
        catch (DuplicateKeyException duplicateKeyException) {
            return false;
        }
    }

    private ConsumerMessageClaimResult resolveExistingClaim(ConsumerMessageRecord record, Duration processingTimeout) {
        int maxAttempts = 3;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            ConsumerMessageDocument existing = mongoTemplate.findById(record.id(), ConsumerMessageDocument.class);
            if (existing == null) {
                if (tryInsertClaim(record)) {
                    return ConsumerMessageClaimResult.ACQUIRED;
                }
                continue;
            }
            ConsumerMessageRecord existingRecord = existing.toRecord();
            ConsumerMessageState state = ConsumerMessageState.from(existingRecord.state());
            if (state == ConsumerMessageState.CONSUMED) {
                return ConsumerMessageClaimResult.ALREADY_CONSUMED;
            }
            if (state == ConsumerMessageState.PARKED) {
                return ConsumerMessageClaimResult.ALREADY_PARKED;
            }
            if (state == ConsumerMessageState.FAILED
                    && tryTakeOverClaim(record, existingRecord, ConsumerMessageState.FAILED)) {
                return ConsumerMessageClaimResult.ACQUIRED;
            }
            if (state == ConsumerMessageState.RETRY_HANDOFF_PENDING || state == ConsumerMessageState.RETRY_WAITING
                    || state == ConsumerMessageState.RETRY_EXHAUSTED) {
                return ConsumerMessageClaimResult.IN_PROGRESS;
            }
            if (state == ConsumerMessageState.PROCESSING
                    && isClaimExpired(existingRecord, processingTimeout, record.updatedAt())
                    && tryTakeOverClaim(record, existingRecord, ConsumerMessageState.PROCESSING)) {
                return ConsumerMessageClaimResult.ACQUIRED;
            }
            if (state == ConsumerMessageState.PROCESSING) {
                return ConsumerMessageClaimResult.IN_PROGRESS;
            }
        }
        return ConsumerMessageClaimResult.IN_PROGRESS;
    }

    private boolean isClaimExpired(ConsumerMessageRecord existing, Duration processingTimeout, Instant now) {
        if (processingTimeout == null || processingTimeout.isZero() || processingTimeout.isNegative()) {
            return false;
        }
        Instant referenceTime = existing.updatedAt() != null ? existing.updatedAt() : existing.createdAt();
        return referenceTime != null && !referenceTime.plus(processingTimeout).isAfter(now);
    }

    private boolean tryTakeOverClaim(ConsumerMessageRecord record, ConsumerMessageRecord existing,
            ConsumerMessageState expectedState) {
        Query query = Query.query(Criteria.where("_id").is(existing.id()).and("state").is(expectedState.name()));
        if (existing.updatedAt() != null) {
            query.addCriteria(Criteria.where("updatedAt").is(existing.updatedAt()));
        }
        UpdateResult updateResult = mongoTemplate.updateFirst(query, buildProcessingClaimUpdate(record),
                ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    private Update buildProcessingClaimUpdate(ConsumerMessageRecord record) {
        return new Update().set("digest", record.digest())
            .set("messageId", record.messageId())
            .set("topic", record.topic())
            .set("partition", record.partition())
            .set("groupId", record.groupId())
            .set("offset", record.offset())
            .set("messageKey", record.messageKey())
            .set("createdAt", record.createdAt())
            .set("state", ConsumerMessageState.PROCESSING.name())
            .set("updatedAt", record.updatedAt())
            .set("claimOwner", record.claimOwner());
    }

    private Update buildParkedClaimUpdate(ConsumerMessageRecord record) {
        return buildProcessingClaimUpdate(record.withState(ConsumerMessageState.PARKED)).set("state",
                ConsumerMessageState.PARKED.name());
    }

    private Query ownerQuery(String id, String claimOwner, ConsumerMessageState expectedState) {
        return Query.query(Criteria.where("_id")
            .is(id)
            .and("state")
            .is(expectedState.name())
            .and("claimOwner")
            .is(claimOwner == null ? "" : claimOwner));
    }

    private Query stateQuery(String id, ConsumerMessageState expectedState) {
        return Query.query(Criteria.where("_id").is(id).and("state").is(expectedState.name()));
    }

    private Query retryWaitingQuery(String id) {
        return Query.query(Criteria.where("_id")
            .is(id)
            .and("state")
            .in(ConsumerMessageState.RETRY_HANDOFF_PENDING.name(), ConsumerMessageState.RETRY_WAITING.name()));
    }

    private ConsumerMessageRecord toProcessingRecord(ConsumerMessageRecord record) {
        Instant now = record.updatedAt() != null ? record.updatedAt() : Instant.now();
        Instant createdAt = record.createdAt() != null ? record.createdAt() : now;
        return new ConsumerMessageRecord(record.id(), record.digest(), record.messageId(), record.topic(),
                record.partition(), record.groupId(), record.offset(), record.messageKey(), createdAt,
                ConsumerMessageState.PROCESSING.name(), now, record.claimOwner());
    }

    private ConsumerMessageRecord mergeState(ConsumerMessageRecord existing, ConsumerMessageRecord latest,
            ConsumerMessageState targetState) {
        return new ConsumerMessageRecord(existing.id(),
                latest.digest() == null || latest.digest().isBlank() ? existing.digest() : latest.digest(),
                latest.messageId() == null || latest.messageId().isBlank() ? existing.messageId() : latest.messageId(),
                latest.topic() == null || latest.topic().isBlank() ? existing.topic() : latest.topic(),
                latest.partition() == null ? existing.partition() : latest.partition(),
                latest.groupId() == null || latest.groupId().isBlank() ? existing.groupId() : latest.groupId(),
                latest.offset() == null ? existing.offset() : latest.offset(),
                latest.messageKey() == null || latest.messageKey().isBlank() ? existing.messageKey()
                        : latest.messageKey(),
                existing.createdAt() == null ? Instant.now() : existing.createdAt(), targetState.name(), Instant.now(),
                latest.claimOwner() == null || latest.claimOwner().isBlank() ? existing.claimOwner()
                        : latest.claimOwner());
    }

}
