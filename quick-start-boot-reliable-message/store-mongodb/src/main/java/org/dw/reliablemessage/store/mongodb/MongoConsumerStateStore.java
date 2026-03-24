package org.dw.reliablemessage.store.mongodb;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.port.ConsumerParkedRecordQuery;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * MongoDB 消费状态存储实现。
 */
public class MongoConsumerStateStore implements ConsumerStateStore {

    private final MongoTemplate mongoTemplate;

    public MongoConsumerStateStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean isConsumed(String digest, String topic, String group) {
        String id = digest + "-" + topic + "-" + group;
        return mongoTemplate.exists(Query.query(Criteria.where("_id").is(id)
                        .and("state").is(ConsumerMessageState.CONSUMED.name())),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG);
    }

    @Override
    public ConsumerMessageClaimResult tryClaimConsumerMessageRecord(ConsumerMessageRecord record, Duration processingTimeout) {
        ConsumerMessageRecord processingRecord = toProcessingRecord(record);
        if (tryInsertClaim(processingRecord)) {
            return ConsumerMessageClaimResult.ACQUIRED;
        }
        return resolveExistingClaim(processingRecord, processingTimeout);
    }

    @Override
    public boolean trySaveConsumerMessageRecord(ConsumerMessageRecord record) {
        return tryInsertClaim(toProcessingRecord(record));
    }

    @Override
    public void saveConsumerMessageRecord(ConsumerMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_LOG);
    }

    @Override
    public void markConsumerMessageConsumed(String id) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(id)),
                new Update()
                        .set("state", ConsumerMessageState.CONSUMED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG
        );
        if (updateResult.getMatchedCount() == 0) {
            throw new IllegalStateException("未找到可完成的消费 claim: " + id);
        }
    }

    @Override
    public void markConsumerMessageFailed(String id) {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(id)),
                new Update()
                        .set("state", ConsumerMessageState.FAILED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG
        );
    }

    @Override
    public void parkConsumerMessageRecord(ConsumerMessageRecord record) {
        ConsumerMessageRecord existing = mongoTemplate.findById(
                record.id(),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG
        );
        if (existing == null) {
            mongoTemplate.save(record.withState(ConsumerMessageState.PARKED), ReliableMessageCollections.CONSUMER_LOG);
            return;
        }
        ConsumerMessageState state = ConsumerMessageState.from(existing.state());
        if (state == ConsumerMessageState.CONSUMED) {
            throw new IllegalStateException("已消费完成的 claim 不允许再进入停车场: " + record.id());
        }
        if (state == ConsumerMessageState.PARKED) {
            mongoTemplate.save(mergeState(existing, record, ConsumerMessageState.PARKED), ReliableMessageCollections.CONSUMER_LOG);
            return;
        }
        mongoTemplate.save(mergeState(existing, record, ConsumerMessageState.PARKED), ReliableMessageCollections.CONSUMER_LOG);
    }

    @Override
    public void deleteConsumerMessageRecord(String id) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(id)),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG);
    }

    @Override
    public void saveConsumerWorkRecord(ConsumerWorkRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_WORK_LOG);
    }

    @Override
    public void saveConsumerParkedRecord(ConsumerParkedRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_PARKED_LOG);
    }

    @Override
    public void deleteConsumerParkedRecord(String parkedId) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(parkedId)),
                ConsumerParkedRecord.class,
                ReliableMessageCollections.CONSUMER_PARKED_LOG);
    }

    @Override
    public Optional<ConsumerParkedRecord> findParkedRecord(String parkedId) {
        return Optional.ofNullable(mongoTemplate.findById(
                parkedId,
                ConsumerParkedRecord.class,
                ReliableMessageCollections.CONSUMER_PARKED_LOG
        ));
    }

    @Override
    public List<ConsumerParkedRecord> findParkedRecords(ConsumerParkedRecordQuery query) {
        Query mongoQuery = new Query().limit(query.limit()).with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (query.digest() != null && !query.digest().isBlank()) {
            mongoQuery.addCriteria(Criteria.where("digest").is(query.digest()));
        }
        if (query.listenerId() != null && !query.listenerId().isBlank()) {
            mongoQuery.addCriteria(Criteria.where("listenerId").is(query.listenerId()));
        }
        if (query.groupId() != null && !query.groupId().isBlank()) {
            mongoQuery.addCriteria(Criteria.where("groupId").is(query.groupId()));
        }
        if (query.status() != null) {
            mongoQuery.addCriteria(Criteria.where("status").is(query.status().name()));
        }
        return mongoTemplate.find(mongoQuery, ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG);
    }

    @Override
    public boolean tryAcquireParkedReplay(String parkedId,
                                          String replayOwner,
                                          Instant replayStartedAt,
                                          Duration replayLockTimeout) {
        Instant leaseThreshold = replayStartedAt.minus(replayLockTimeout == null ? Duration.ofMinutes(5) : replayLockTimeout);
        Query query = Query.query(Criteria.where("_id").is(parkedId)
                .and("status").is(ConsumerParkedStatus.PARKED.name()))
                .addCriteria(new Criteria().orOperator(
                        Criteria.where("replayStartedAt").exists(false),
                        Criteria.where("replayStartedAt").lt(leaseThreshold)
                ));
        Update update = new Update()
                .set("replayOwner", replayOwner)
                .set("replayStartedAt", replayStartedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG)
                .getModifiedCount() > 0;
    }

    @Override
    public void releaseParkedReplay(String parkedId, String replayOwner) {
        Query query = Query.query(Criteria.where("_id").is(parkedId)
                .and("status").is(ConsumerParkedStatus.PARKED.name())
                .and("replayOwner").is(replayOwner));
        Update update = new Update()
                .unset("replayOwner")
                .unset("replayStartedAt");
        mongoTemplate.updateFirst(query, update, ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG);
    }

    @Override
    public boolean renewParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt) {
        Query query = Query.query(Criteria.where("_id").is(parkedId)
                .and("status").is(ConsumerParkedStatus.PARKED.name())
                .and("replayOwner").is(replayOwner));
        Update update = new Update()
                .set("replayStartedAt", replayStartedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean markParkedRecordReplayed(String parkedId, String replayOwner, Instant replayedAt) {
        Query query = Query.query(Criteria.where("_id").is(parkedId)
                .and("status").is(ConsumerParkedStatus.PARKED.name())
                .and("replayOwner").is(replayOwner));
        Update update = new Update()
                .set("status", ConsumerParkedStatus.REPLAYED.name())
                .set("replayedAt", replayedAt)
                .unset("replayOwner")
                .unset("replayStartedAt");
        return mongoTemplate.updateFirst(query, update, ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG)
                .getModifiedCount() > 0;
    }

    @Override
    public Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group) {
        String id = topic + "-" + partition + "-" + group;
        return Optional.ofNullable(mongoTemplate.findById(id, ConsumerOffsetRecord.class,
                ReliableMessageCollections.CONSUMER_OFFSET_LOG));
    }

    @Override
    public void saveOffset(ConsumerOffsetRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_OFFSET_LOG);
    }

    private boolean tryInsertClaim(ConsumerMessageRecord record) {
        try {
            mongoTemplate.insert(record, ReliableMessageCollections.CONSUMER_LOG);
            return true;
        } catch (DuplicateKeyException duplicateKeyException) {
            return false;
        }
    }

    private ConsumerMessageClaimResult resolveExistingClaim(ConsumerMessageRecord record, Duration processingTimeout) {
        int maxAttempts = 3;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            ConsumerMessageRecord existing = mongoTemplate.findById(
                    record.id(),
                    ConsumerMessageRecord.class,
                    ReliableMessageCollections.CONSUMER_LOG
            );
            if (existing == null) {
                if (tryInsertClaim(record)) {
                    return ConsumerMessageClaimResult.ACQUIRED;
                }
                continue;
            }
            ConsumerMessageState state = ConsumerMessageState.from(existing.state());
            if (state == ConsumerMessageState.CONSUMED) {
                return ConsumerMessageClaimResult.ALREADY_CONSUMED;
            }
            if (state == ConsumerMessageState.PARKED) {
                return ConsumerMessageClaimResult.ALREADY_PARKED;
            }
            if (state == ConsumerMessageState.FAILED && tryTakeOverClaim(record, existing, ConsumerMessageState.FAILED)) {
                return ConsumerMessageClaimResult.ACQUIRED;
            }
            if (state == ConsumerMessageState.PROCESSING
                    && isClaimExpired(existing, processingTimeout, record.updatedAt())
                    && tryTakeOverClaim(record, existing, ConsumerMessageState.PROCESSING)) {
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

    private boolean tryTakeOverClaim(ConsumerMessageRecord record,
                                     ConsumerMessageRecord existing,
                                     ConsumerMessageState expectedState) {
        Query query = Query.query(Criteria.where("_id").is(existing.id())
                .and("state").is(expectedState.name()));
        if (existing.updatedAt() != null) {
            query.addCriteria(Criteria.where("updatedAt").is(existing.updatedAt()));
        }
        UpdateResult updateResult = mongoTemplate.updateFirst(
                query,
                buildProcessingClaimUpdate(record),
                ConsumerMessageRecord.class,
                ReliableMessageCollections.CONSUMER_LOG
        );
        return updateResult.getModifiedCount() > 0;
    }

    private Update buildProcessingClaimUpdate(ConsumerMessageRecord record) {
        return new Update()
                .set("digest", record.digest())
                .set("messageId", record.messageId())
                .set("topic", record.topic())
                .set("partition", record.partition())
                .set("groupId", record.groupId())
                .set("offset", record.offset())
                .set("messageKey", record.messageKey())
                .set("createdAt", record.createdAt())
                .set("state", ConsumerMessageState.PROCESSING.name())
                .set("updatedAt", record.updatedAt());
    }

    private ConsumerMessageRecord toProcessingRecord(ConsumerMessageRecord record) {
        Instant now = record.updatedAt() != null ? record.updatedAt() : Instant.now();
        Instant createdAt = record.createdAt() != null ? record.createdAt() : now;
        return new ConsumerMessageRecord(
                record.id(),
                record.digest(),
                record.messageId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.messageKey(),
                createdAt,
                ConsumerMessageState.PROCESSING.name(),
                now
        );
    }

    private ConsumerMessageRecord mergeState(ConsumerMessageRecord existing,
                                             ConsumerMessageRecord latest,
                                             ConsumerMessageState targetState) {
        return new ConsumerMessageRecord(
                existing.id(),
                latest.digest() == null || latest.digest().isBlank() ? existing.digest() : latest.digest(),
                latest.messageId() == null || latest.messageId().isBlank() ? existing.messageId() : latest.messageId(),
                latest.topic() == null || latest.topic().isBlank() ? existing.topic() : latest.topic(),
                latest.partition() == null ? existing.partition() : latest.partition(),
                latest.groupId() == null || latest.groupId().isBlank() ? existing.groupId() : latest.groupId(),
                latest.offset() == null ? existing.offset() : latest.offset(),
                latest.messageKey() == null || latest.messageKey().isBlank() ? existing.messageKey() : latest.messageKey(),
                existing.createdAt() == null ? Instant.now() : existing.createdAt(),
                targetState.name(),
                Instant.now()
        );
    }
}
