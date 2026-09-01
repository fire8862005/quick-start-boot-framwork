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
public class MongoConsumerRetryStore implements ConsumerRetryStore, ConsumerStorageAdapter {

    private final MongoTemplate mongoTemplate;

    private final MongoPendingHandoffRecovery pendingHandoffRecovery;

    public MongoConsumerRetryStore(MongoTemplate mongoTemplate, MongoConsumerRetryHandoff pendingHandoffRecovery) {
        this.mongoTemplate = mongoTemplate;
        this.pendingHandoffRecovery = pendingHandoffRecovery;
    }

    @Override
    public String providerId() {
        return "mongo";
    }

    @Override
    public Set<ConsumerStorageCapability> capabilities() {
        return Set.of(ConsumerStorageCapability.RETRY);
    }

    @Override
    public void saveConsumerRetryRecord(ConsumerRetryRecord record) {
        mongoTemplate.save(ConsumerRetryDocument.fromRecord(record));
    }

    @Override
    public List<ConsumerRetryRecord> findDueConsumerRetryRecords(Instant now, int limit) {
        pendingHandoffRecovery.recoverPendingHandoffs(Math.max(1, limit));
        Query query = Query
            .query(Criteria.where("state")
                .is(ConsumerRetryState.WAITING.name())
                .and("nextRetryAt")
                .lte(now == null ? Instant.now() : now))
            .with(Sort.by(Sort.Direction.ASC, "nextRetryAt"))
            .limit(Math.max(1, limit));
        return mongoTemplate.find(query, ConsumerRetryDocument.class)
            .stream()
            .map(ConsumerRetryDocument::toRecord)
            .toList();
    }

    @Override
    public boolean tryAcquireConsumerRetry(String retryId, String owner, Instant now, Duration leaseTimeout) {
        Instant acquiredAt = now == null ? Instant.now() : now;
        Instant leaseThreshold = acquiredAt.minus(leaseTimeout == null ? Duration.ofMinutes(5) : leaseTimeout);
        Query query = Query.query(Criteria.where("_id").is(retryId))
            .addCriteria(new Criteria().orOperator(Criteria.where("state").is(ConsumerRetryState.WAITING.name()),
                    new Criteria().andOperator(Criteria.where("state").is(ConsumerRetryState.PROCESSING.name()),
                            new Criteria().orOperator(Criteria.where("claimOwnerUpdatedAt").exists(false),
                                    Criteria.where("claimOwnerUpdatedAt").lt(leaseThreshold)))));
        Update update = new Update().set("state", ConsumerRetryState.PROCESSING.name())
            .set("claimOwner", owner == null ? "" : owner)
            .set("claimOwnerUpdatedAt", acquiredAt)
            .set("updatedAt", acquiredAt);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class).getModifiedCount() > 0;
    }

    @Override
    public boolean renewConsumerRetry(String retryId, String owner, Instant now) {
        Instant renewedAt = now == null ? Instant.now() : now;
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update().set("claimOwnerUpdatedAt", renewedAt).set("updatedAt", renewedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class).getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerRetryCompleted(String retryId, String owner, Instant completedAt) {
        Instant now = completedAt == null ? Instant.now() : completedAt;
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update().set("state", ConsumerRetryState.COMPLETED.name())
            .unset("claimOwner")
            .unset("claimOwnerUpdatedAt")
            .set("updatedAt", now);
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class).getModifiedCount() > 0;
    }

    @Override
    public boolean rescheduleConsumerRetryRecord(ConsumerRetryRecord record, String owner) {
        Query query = retryOwnerQuery(record.id(), owner, ConsumerRetryState.PROCESSING);
        Update update = new Update().set("attempt", record.attempt())
            .set("maxAttempts", record.maxAttempts())
            .set("nextRetryAt", record.nextRetryAt())
            .set("lastFailureCode", record.lastFailureCode())
            .set("lastFailureReason", record.lastFailureReason())
            .set("state", ConsumerRetryState.WAITING.name())
            .unset("claimOwner")
            .unset("claimOwnerUpdatedAt")
            .set("updatedAt", record.updatedAt() == null ? Instant.now() : record.updatedAt());
        return mongoTemplate.updateFirst(query, update, ConsumerRetryDocument.class).getModifiedCount() > 0;
    }

    @Override
    public void releaseConsumerRetry(String retryId, String owner) {
        Query query = retryOwnerQuery(retryId, owner, ConsumerRetryState.PROCESSING);
        Update update = new Update().set("state", ConsumerRetryState.WAITING.name())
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
                Query.query(Criteria.where("_id")
                    .is(retryId)
                    .and("state")
                    .in(ConsumerRetryState.WAITING.name(), ConsumerRetryState.PROCESSING.name())),
                new Update().set("state", ConsumerRetryState.ORPHANED.name())
                    .set("lastFailureCode", "reliable-message.retry.orphaned")
                    .set("lastFailureReason", reason == null || reason.isBlank() ? "listener-not-found" : reason)
                    .unset("claimOwner")
                    .unset("claimOwnerUpdatedAt")
                    .set("updatedAt", now),
                ConsumerRetryDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    private Query retryOwnerQuery(String retryId, String owner, ConsumerRetryState expectedState) {
        return Query.query(Criteria.where("_id")
            .is(retryId)
            .and("state")
            .is(expectedState.name())
            .and("claimOwner")
            .is(owner == null ? "" : owner));
    }

}
