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
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedReplayCompletionCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerBlockDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerCommitDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerOffsetDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerRetryDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerWorkDocument;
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
    private final ConsumerRetryHandoffStrategy retryHandoffStrategy;
    private final ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy;

    public MongoConsumerStateStore(MongoTemplate mongoTemplate) {
        this(mongoTemplate, null, null);
    }

    public MongoConsumerStateStore(MongoTemplate mongoTemplate, ConsumerRetryHandoffStrategy retryHandoffStrategy) {
        this(mongoTemplate, retryHandoffStrategy, null);
    }

    public MongoConsumerStateStore(MongoTemplate mongoTemplate,
                                   ConsumerRetryHandoffStrategy retryHandoffStrategy,
                                   ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy) {
        this.mongoTemplate = mongoTemplate;
        this.retryHandoffStrategy = retryHandoffStrategy == null
                ? new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)
                : retryHandoffStrategy;
        this.parkedReplayCompletionStrategy = parkedReplayCompletionStrategy == null
                ? new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate)
                : parkedReplayCompletionStrategy;
    }

    @Override
    public boolean isConsumed(String digest, String topic, String group) {
        String id = digest + "-" + topic + "-" + group;
        return mongoTemplate.exists(Query.query(Criteria.where("_id").is(id)
                        .and("state").is(ConsumerMessageState.CONSUMED.name())),
                ConsumerMessageDocument.class);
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
        mongoTemplate.save(ConsumerMessageDocument.fromRecord(record));
    }

    @Override
    public void markConsumerMessageConsumed(String id) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(id)),
                new Update()
                        .set("state", ConsumerMessageState.CONSUMED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class
        );
        if (updateResult.getMatchedCount() == 0) {
            throw new IllegalStateException("未找到可完成的消费 claim: " + id);
        }
    }

    @Override
    public boolean markConsumerMessageConsumed(String id, String claimOwner) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update()
                        .set("state", ConsumerMessageState.CONSUMED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void markConsumerMessageFailed(String id) {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(id)),
                new Update()
                        .set("state", ConsumerMessageState.FAILED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class
        );
    }

    @Override
    public boolean markConsumerMessageFailed(String id, String claimOwner) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update()
                        .set("state", ConsumerMessageState.FAILED.name())
                        .set("updatedAt", Instant.now()),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean renewConsumerMessageClaim(String id, String claimOwner, Instant renewedAt) {
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update().set("updatedAt", renewedAt == null ? Instant.now() : renewedAt),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean handoffConsumerMessageToRetry(ConsumerRetryHandoffCommand command) {
        if (command == null || command.retryRecord() == null || command.blockRecord() == null) {
            throw new IllegalArgumentException("retry handoff 命令不能为空");
        }
        return retryHandoffStrategy.handoff(command);
    }

    @Override
    public boolean markConsumerMessageRetryWaiting(String id, String claimOwner, Instant waitingAt) {
        Instant now = waitingAt == null ? Instant.now() : waitingAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                new Update()
                        .set("state", ConsumerMessageState.RETRY_WAITING.name())
                        .set("updatedAt", now),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean isConsumerMessageRetryWaiting(String id) {
        return mongoTemplate.exists(retryWaitingQuery(id), ConsumerMessageDocument.class);
    }

    @Override
    public boolean isConsumerMessageRetryExhausted(String id) {
        return mongoTemplate.exists(stateQuery(id, ConsumerMessageState.RETRY_EXHAUSTED), ConsumerMessageDocument.class);
    }

    @Override
    public boolean markConsumerMessageConsumedAfterRetry(String id, Instant completedAt) {
        Instant now = completedAt == null ? Instant.now() : completedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                retryWaitingQuery(id),
                new Update()
                        .set("state", ConsumerMessageState.CONSUMED.name())
                        .set("updatedAt", now)
                        .unset("claimOwner"),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerMessageFailedAfterRetry(String id, Instant failedAt) {
        Instant now = failedAt == null ? Instant.now() : failedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                retryWaitingQuery(id),
                new Update()
                        .set("state", ConsumerMessageState.RETRY_EXHAUSTED.name())
                        .set("updatedAt", now)
                        .unset("claimOwner"),
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean parkConsumerMessageRecordAfterRetry(String id, ConsumerMessageRecord record, Instant parkedAt) {
        Update update = buildParkedClaimUpdate(record)
                .set("updatedAt", parkedAt == null ? Instant.now() : parkedAt)
                .unset("claimOwner");
        UpdateResult updateResult = mongoTemplate.updateFirst(
                retryWaitingQuery(id),
                update,
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void parkConsumerMessageRecord(ConsumerMessageRecord record) {
        ConsumerMessageDocument existing = mongoTemplate.findById(
                record.id(),
                ConsumerMessageDocument.class
        );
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
            mongoTemplate.save(ConsumerMessageDocument.fromRecord(
                    mergeState(existingRecord, record, ConsumerMessageState.PARKED)
            ));
            return;
        }
        mongoTemplate.save(ConsumerMessageDocument.fromRecord(
                mergeState(existingRecord, record, ConsumerMessageState.PARKED)
        ));
    }

    @Override
    public boolean parkConsumerMessageRecord(String id, String claimOwner, ConsumerMessageRecord record) {
        Update update = buildParkedClaimUpdate(record);
        UpdateResult updateResult = mongoTemplate.updateFirst(
                ownerQuery(id, claimOwner, ConsumerMessageState.PROCESSING),
                update,
                ConsumerMessageDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void deleteConsumerMessageRecord(String id) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(id)), ConsumerMessageDocument.class);
    }

    @Override
    public void saveConsumerWorkRecord(ConsumerWorkRecord record) {
        mongoTemplate.save(ConsumerWorkDocument.fromRecord(record));
    }

    @Override
    public void saveConsumerParkedRecord(ConsumerParkedRecord record) {
        mongoTemplate.save(ConsumerParkedDocument.fromRecord(record));
    }

    @Override
    public void deleteConsumerParkedRecord(String parkedId) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(parkedId)), ConsumerParkedDocument.class);
    }

    @Override
    public Optional<ConsumerParkedRecord> findParkedRecord(String parkedId) {
        return Optional.ofNullable(mongoTemplate.findById(parkedId, ConsumerParkedDocument.class))
                .map(ConsumerParkedDocument::toRecord);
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
        return mongoTemplate.find(mongoQuery, ConsumerParkedDocument.class).stream()
                .map(ConsumerParkedDocument::toRecord)
                .toList();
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
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class)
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
        mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class);
    }

    @Override
    public boolean renewParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt) {
        Query query = Query.query(Criteria.where("_id").is(parkedId)
                .and("status").is(ConsumerParkedStatus.PARKED.name())
                .and("replayOwner").is(replayOwner));
        Update update = new Update()
                .set("replayStartedAt", replayStartedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class)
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
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean completeParkedReplay(String parkedId, String claimId, String replayOwner, Instant replayedAt) {
        return parkedReplayCompletionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                parkedId,
                claimId,
                replayOwner,
                replayedAt
        ));
    }

    @Override
    public void saveConsumerRetryRecord(ConsumerRetryRecord record) {
        mongoTemplate.save(ConsumerRetryDocument.fromRecord(record));
    }

    @Override
    public List<ConsumerRetryRecord> findDueConsumerRetryRecords(Instant now, int limit) {
        retryHandoffStrategy.recoverPendingHandoffs(Math.max(1, limit));
        Query query = Query.query(Criteria.where("state").is(ConsumerRetryState.WAITING.name())
                        .and("nextRetryAt").lte(now == null ? Instant.now() : now))
                .with(Sort.by(Sort.Direction.ASC, "nextRetryAt"))
                .limit(Math.max(1, limit));
        return mongoTemplate.find(query, ConsumerRetryDocument.class).stream()
                .map(ConsumerRetryDocument::toRecord)
                .toList();
    }

    @Override
    public boolean tryAcquireConsumerRetry(String retryId, String owner, Instant now, Duration leaseTimeout) {
        Instant acquiredAt = now == null ? Instant.now() : now;
        Instant leaseThreshold = acquiredAt.minus(leaseTimeout == null ? Duration.ofMinutes(5) : leaseTimeout);
        Query query = Query.query(Criteria.where("_id").is(retryId))
                .addCriteria(new Criteria().orOperator(
                        Criteria.where("state").is(ConsumerRetryState.WAITING.name()),
                        new Criteria().andOperator(
                                Criteria.where("state").is(ConsumerRetryState.PROCESSING.name()),
                                new Criteria().orOperator(
                                        Criteria.where("claimOwnerUpdatedAt").exists(false),
                                        Criteria.where("claimOwnerUpdatedAt").lt(leaseThreshold)
                                )
                        )
                ));
        Update update = new Update()
                .set("state", ConsumerRetryState.PROCESSING.name())
                .set("claimOwner", owner == null ? "" : owner)
                .set("claimOwnerUpdatedAt", acquiredAt)
                .set("updatedAt", acquiredAt);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean renewConsumerRetry(String retryId, String owner, Instant now) {
        Instant renewedAt = now == null ? Instant.now() : now;
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update()
                .set("claimOwnerUpdatedAt", renewedAt)
                .set("updatedAt", renewedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerRetryCompleted(String retryId, String owner, Instant completedAt) {
        Instant now = completedAt == null ? Instant.now() : completedAt;
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update()
                .set("state", ConsumerRetryState.COMPLETED.name())
                .unset("claimOwner")
                .unset("claimOwnerUpdatedAt")
                .set("updatedAt", now);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean rescheduleConsumerRetryRecord(ConsumerRetryRecord record, String owner) {
        Query query = retryOwnerQuery(record.id(), owner, ConsumerRetryState.PROCESSING);
        Update update = new Update()
                .set("attempt", record.attempt())
                .set("maxAttempts", record.maxAttempts())
                .set("nextRetryAt", record.nextRetryAt())
                .set("lastFailureCode", record.lastFailureCode())
                .set("lastFailureReason", record.lastFailureReason())
                .set("state", ConsumerRetryState.WAITING.name())
                .unset("claimOwner")
                .unset("claimOwnerUpdatedAt")
                .set("updatedAt", record.updatedAt() == null ? Instant.now() : record.updatedAt());
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public void releaseConsumerRetry(String retryId, String owner) {
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update()
                .set("state", ConsumerRetryState.WAITING.name())
                .unset("claimOwner")
                .unset("claimOwnerUpdatedAt")
                .set("updatedAt", Instant.now());
        mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class);
    }

    @Override
    public void deleteConsumerRetryRecord(String retryId) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(retryId)), ConsumerRetryDocument.class);
    }

    @Override
    public boolean markConsumerRetryOrphaned(String retryId, String reason, Instant orphanedAt) {
        Instant now = orphanedAt == null ? Instant.now() : orphanedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(retryId)
                        .and("state").in(ConsumerRetryState.WAITING.name(), ConsumerRetryState.PROCESSING.name())),
                new Update()
                        .set("state", ConsumerRetryState.ORPHANED.name())
                        .set("lastFailureCode", "reliable-message.retry.orphaned")
                        .set("lastFailureReason", reason == null || reason.isBlank() ? "listener-not-found" : reason)
                        .unset("claimOwner")
                        .unset("claimOwnerUpdatedAt")
                        .set("updatedAt", now),
                ConsumerRetryDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public void saveConsumerBlockRecord(ConsumerBlockRecord record) {
        mongoTemplate.save(ConsumerBlockDocument.fromRecord(record));
    }

    @Override
    public Optional<ConsumerBlockRecord> findBlockingConsumerBlockRecord(String listenerId,
                                                                         String groupId,
                                                                         String topic,
                                                                         Integer partition) {
        Optional<ConsumerBlockRecord> pendingBlock = retryHandoffStrategy.findPendingBlockingRecord(
                listenerId, groupId, topic, partition);
        if (pendingBlock.isPresent()) {
            return pendingBlock;
        }
        Query query = Query.query(Criteria.where("listenerId").is(listenerId)
                        .and("groupId").is(groupId)
                        .and("topic").is(topic)
                        .and("partition").is(partition)
                        .and("state").in(ConsumerBlockState.ACTIVE.name(), ConsumerBlockState.RETRY_EXHAUSTED.name()))
                .with(Sort.by(Sort.Direction.ASC, "offset", "createdAt"));
        return Optional.ofNullable(mongoTemplate.findOne(query, ConsumerBlockDocument.class))
                .map(ConsumerBlockDocument::toRecord);
    }

    @Override
    public void deleteConsumerBlockRecord(String blockId) {
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(blockId)), ConsumerBlockDocument.class);
    }

    @Override
    public boolean markConsumerBlockRetryExhausted(String blockId, Instant exhaustedAt) {
        Instant now = exhaustedAt == null ? Instant.now() : exhaustedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(blockId)
                        .and("state").is(ConsumerBlockState.ACTIVE.name())),
                new Update()
                        .set("state", ConsumerBlockState.RETRY_EXHAUSTED.name())
                        .set("updatedAt", now),
                ConsumerBlockDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group) {
        String id = topic + "-" + partition + "-" + group;
        return Optional.ofNullable(mongoTemplate.findById(id, ConsumerOffsetDocument.class))
                .map(ConsumerOffsetDocument::toRecord);
    }

    @Override
    public void saveOffset(ConsumerOffsetRecord record) {
        mongoTemplate.save(ConsumerOffsetDocument.fromRecord(record));
    }

    @Override
    public void saveConsumerCommitRecord(ConsumerCommitRecord record) {
        mongoTemplate.insert(ConsumerCommitDocument.fromRecord(record));
    }

    @Override
    public boolean markConsumerCommitAcked(String commitId, Instant ackedAt) {
        Instant now = ackedAt == null ? Instant.now() : ackedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(commitId)
                        .and("state").is(ConsumerCommitState.PENDING.name())),
                new Update()
                        .set("state", ConsumerCommitState.ACKED.name())
                        .set("ackedAt", now)
                        .set("updatedAt", now),
                ConsumerCommitDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerCommitOffsetSaved(String commitId, Instant offsetSavedAt) {
        Instant now = offsetSavedAt == null ? Instant.now() : offsetSavedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(commitId)
                        .and("state").is(ConsumerCommitState.ACKED.name())),
                new Update()
                        .set("state", ConsumerCommitState.OFFSET_SAVED.name())
                        .set("offsetSavedAt", now)
                        .set("updatedAt", now),
                ConsumerCommitDocument.class
        );
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public Optional<ConsumerCommitRecord> findLatestAckedConsumerCommit(String topic, int partition, String group) {
        // offset provider 优先取最高 offset；cursor-only provider 的 offset 为空，按 ackedAt/updatedAt 取最新 ACKED 证据。
        Query query = Query.query(Criteria.where("topic").is(topic)
                        .and("partition").is(partition)
                        .and("groupId").is(group)
                        .and("state").is(ConsumerCommitState.ACKED.name()))
                .with(Sort.by(Sort.Direction.DESC, "offset", "ackedAt", "updatedAt"))
                .limit(1);
        return Optional.ofNullable(mongoTemplate.findOne(query, ConsumerCommitDocument.class))
                .map(ConsumerCommitDocument::toRecord);
    }

    private boolean tryInsertClaim(ConsumerMessageRecord record) {
        try {
            mongoTemplate.insert(ConsumerMessageDocument.fromRecord(record));
            return true;
        } catch (DuplicateKeyException duplicateKeyException) {
            return false;
        }
    }

    private ConsumerMessageClaimResult resolveExistingClaim(ConsumerMessageRecord record, Duration processingTimeout) {
        int maxAttempts = 3;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            ConsumerMessageDocument existing = mongoTemplate.findById(
                    record.id(),
                    ConsumerMessageDocument.class
            );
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
            if (state == ConsumerMessageState.FAILED && tryTakeOverClaim(record, existingRecord, ConsumerMessageState.FAILED)) {
                return ConsumerMessageClaimResult.ACQUIRED;
            }
            if (state == ConsumerMessageState.RETRY_HANDOFF_PENDING
                    || state == ConsumerMessageState.RETRY_WAITING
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
                ConsumerMessageDocument.class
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
                .set("updatedAt", record.updatedAt())
                .set("claimOwner", record.claimOwner());
    }

    private Update buildParkedClaimUpdate(ConsumerMessageRecord record) {
        return buildProcessingClaimUpdate(record.withState(ConsumerMessageState.PARKED))
                .set("state", ConsumerMessageState.PARKED.name());
    }

    private Query ownerQuery(String id, String claimOwner, ConsumerMessageState expectedState) {
        return Query.query(Criteria.where("_id").is(id)
                .and("state").is(expectedState.name())
                .and("claimOwner").is(claimOwner == null ? "" : claimOwner));
    }

    private Query stateQuery(String id, ConsumerMessageState expectedState) {
        return Query.query(Criteria.where("_id").is(id)
                .and("state").is(expectedState.name()));
    }

    private Query retryWaitingQuery(String id) {
        return Query.query(Criteria.where("_id").is(id)
                .and("state").in(ConsumerMessageState.RETRY_HANDOFF_PENDING.name(),
                        ConsumerMessageState.RETRY_WAITING.name()));
    }

    private Query retryOwnerQuery(String retryId, String owner, ConsumerRetryState expectedState) {
        return Query.query(Criteria.where("_id").is(retryId)
                .and("state").is(expectedState.name())
                .and("claimOwner").is(owner == null ? "" : owner));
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
                now,
                record.claimOwner()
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
                Instant.now(),
                latest.claimOwner() == null || latest.claimOwner().isBlank() ? existing.claimOwner() : latest.claimOwner()
        );
    }
}
