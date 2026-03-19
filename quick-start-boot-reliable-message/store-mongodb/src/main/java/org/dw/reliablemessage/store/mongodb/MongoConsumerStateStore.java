package org.dw.reliablemessage.store.mongodb;

import java.util.Optional;

import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.mongodb.core.MongoTemplate;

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
        return mongoTemplate.exists(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is(id)),
                ReliableMessageCollections.CONSUMER_LOG
        );
    }

    @Override
    public void saveConsumerMessageRecord(ConsumerMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_LOG);
    }

    @Override
    public void saveConsumerWorkRecord(ConsumerWorkRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.CONSUMER_WORK_LOG);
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
}
