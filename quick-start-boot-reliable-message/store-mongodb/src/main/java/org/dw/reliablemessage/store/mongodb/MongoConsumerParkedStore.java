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
public class MongoConsumerParkedStore implements ConsumerParkedStore, ConsumerStorageAdapter {

    private final MongoTemplate mongoTemplate;

    private final ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy;

    public MongoConsumerParkedStore(MongoTemplate mongoTemplate,
            ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy) {
        this.mongoTemplate = mongoTemplate;
        this.parkedReplayCompletionStrategy = parkedReplayCompletionStrategy;
    }

    @Override
    public String providerId() {
        return "mongo";
    }

    @Override
    public Set<ConsumerStorageCapability> capabilities() {
        return Set.of(ConsumerStorageCapability.PARKED);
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
        return mongoTemplate.find(mongoQuery, ConsumerParkedDocument.class)
            .stream()
            .map(ConsumerParkedDocument::toRecord)
            .toList();
    }

    @Override
    public boolean tryAcquireParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt,
            Duration replayLockTimeout) {
        Instant leaseThreshold = replayStartedAt
            .minus(replayLockTimeout == null ? Duration.ofMinutes(5) : replayLockTimeout);
        Query query = Query
            .query(Criteria.where("_id").is(parkedId).and("status").is(ConsumerParkedStatus.PARKED.name()))
            .addCriteria(new Criteria().orOperator(Criteria.where("replayStartedAt").exists(false),
                    Criteria.where("replayStartedAt").lt(leaseThreshold)));
        Update update = new Update().set("replayOwner", replayOwner).set("replayStartedAt", replayStartedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class).getModifiedCount() > 0;
    }

    @Override
    public void releaseParkedReplay(String parkedId, String replayOwner) {
        Query query = Query.query(Criteria.where("_id")
            .is(parkedId)
            .and("status")
            .is(ConsumerParkedStatus.PARKED.name())
            .and("replayOwner")
            .is(replayOwner));
        Update update = new Update().unset("replayOwner").unset("replayStartedAt");
        mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class);
    }

    @Override
    public boolean renewParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt) {
        Query query = Query.query(Criteria.where("_id")
            .is(parkedId)
            .and("status")
            .is(ConsumerParkedStatus.PARKED.name())
            .and("replayOwner")
            .is(replayOwner));
        Update update = new Update().set("replayStartedAt", replayStartedAt);
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class).getModifiedCount() > 0;
    }

    @Override
    public boolean markParkedRecordReplayed(String parkedId, String replayOwner, Instant replayedAt) {
        Query query = Query.query(Criteria.where("_id")
            .is(parkedId)
            .and("status")
            .is(ConsumerParkedStatus.PARKED.name())
            .and("replayOwner")
            .is(replayOwner));
        Update update = new Update().set("status", ConsumerParkedStatus.REPLAYED.name())
            .set("replayedAt", replayedAt)
            .unset("replayOwner")
            .unset("replayStartedAt");
        return mongoTemplate.updateFirst(query, update, ConsumerParkedDocument.class).getModifiedCount() > 0;
    }

    @Override
    public boolean completeParkedReplay(String parkedId, String claimId, String replayOwner, Instant replayedAt) {
        return parkedReplayCompletionStrategy
            .complete(new ConsumerParkedReplayCompletionCommand(parkedId, claimId, replayOwner, replayedAt));
    }

}
