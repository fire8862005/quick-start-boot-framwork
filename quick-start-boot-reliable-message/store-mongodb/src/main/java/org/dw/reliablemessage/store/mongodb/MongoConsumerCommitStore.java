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
public class MongoConsumerCommitStore implements ConsumerCommitLedger, ConsumerOffsetStore, ConsumerStorageAdapter {

    private final MongoTemplate mongoTemplate;

    public MongoConsumerCommitStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public String providerId() {
        return "mongo";
    }

    @Override
    public Set<ConsumerStorageCapability> capabilities() {
        return Set.of(ConsumerStorageCapability.COMMIT, ConsumerStorageCapability.OFFSET);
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
                Query.query(Criteria.where("_id").is(commitId).and("state").is(ConsumerCommitState.PENDING.name())),
                new Update().set("state", ConsumerCommitState.ACKED.name()).set("ackedAt", now).set("updatedAt", now),
                ConsumerCommitDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public boolean markConsumerCommitOffsetSaved(String commitId, Instant offsetSavedAt) {
        Instant now = offsetSavedAt == null ? Instant.now() : offsetSavedAt;
        UpdateResult updateResult = mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(commitId).and("state").is(ConsumerCommitState.ACKED.name())),
                new Update().set("state", ConsumerCommitState.OFFSET_SAVED.name())
                    .set("offsetSavedAt", now)
                    .set("updatedAt", now),
                ConsumerCommitDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    @Override
    public Optional<ConsumerCommitRecord> findLatestAckedConsumerCommit(String topic, int partition, String group) {
        // offset provider 优先取最高 offset；cursor-only provider 的 offset 为空，按
        // ackedAt/updatedAt 取最新 ACKED 证据。
        Query query = Query
            .query(Criteria.where("topic")
                .is(topic)
                .and("partition")
                .is(partition)
                .and("groupId")
                .is(group)
                .and("state")
                .is(ConsumerCommitState.ACKED.name()))
            .with(Sort.by(Sort.Direction.DESC, "offset", "ackedAt", "updatedAt"))
            .limit(1);
        return Optional.ofNullable(mongoTemplate.findOne(query, ConsumerCommitDocument.class))
            .map(ConsumerCommitDocument::toRecord);
    }

}
