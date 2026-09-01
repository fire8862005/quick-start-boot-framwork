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
public class MongoConsumerBlockStore implements ConsumerBlockStore, ConsumerStorageAdapter {

    private final MongoTemplate mongoTemplate;

    private final MongoPendingHandoffBlockReader pendingHandoffBlockReader;

    public MongoConsumerBlockStore(MongoTemplate mongoTemplate,
            MongoPendingHandoffBlockReader pendingHandoffBlockReader) {
        this.mongoTemplate = mongoTemplate;
        this.pendingHandoffBlockReader = pendingHandoffBlockReader;
    }

    @Override
    public String providerId() {
        return "mongo";
    }

    @Override
    public Set<ConsumerStorageCapability> capabilities() {
        return Set.of(ConsumerStorageCapability.BLOCK);
    }

    @Override
    public void saveConsumerBlockRecord(ConsumerBlockRecord record) {
        mongoTemplate.save(ConsumerBlockDocument.fromRecord(record));
    }

    @Override
    public Optional<ConsumerBlockRecord> findBlockingConsumerBlockRecord(String listenerId, String groupId,
            String topic, Integer partition) {
        Optional<ConsumerBlockRecord> pendingBlock = pendingHandoffBlockReader.findPendingBlockingRecord(listenerId,
                groupId, topic, partition);
        if (pendingBlock.isPresent()) {
            return pendingBlock;
        }
        Query query = Query
            .query(Criteria.where("listenerId")
                .is(listenerId)
                .and("groupId")
                .is(groupId)
                .and("topic")
                .is(topic)
                .and("partition")
                .is(partition)
                .and("state")
                .in(ConsumerBlockState.ACTIVE.name(), ConsumerBlockState.RETRY_EXHAUSTED.name()))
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
                Query.query(Criteria.where("_id").is(blockId).and("state").is(ConsumerBlockState.ACTIVE.name())),
                new Update().set("state", ConsumerBlockState.RETRY_EXHAUSTED.name()).set("updatedAt", now),
                ConsumerBlockDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

}
