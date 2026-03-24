package org.dw.reliablemessage.store.mongodb;

import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.DeadMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * MongoDB 生产日志存储实现。
 */
public class MongoProducerLogStore implements ProducerLogStore {

    private final MongoTemplate mongoTemplate;

    public MongoProducerLogStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void saveRequestLog(ProducerRequestLogRecord requestLog) {
        mongoTemplate.save(requestLog, ReliableMessageCollections.PRODUCER_REQUEST_LOG);
    }

    @Override
    public void saveProcessingRecord(ProcessingMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.PROCESSING_LOG);
    }

    @Override
    public Optional<ProcessingMessageRecord> findProcessingRecord(String digest) {
        return Optional.ofNullable(mongoTemplate.findById(digest, ProcessingMessageRecord.class,
                ReliableMessageCollections.PROCESSING_LOG));
    }

    @Override
    public void updateProcessingRecord(ProcessingMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.PROCESSING_LOG);
    }

    @Override
    public boolean touchDispatchingRecord(String digest) {
        return mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(digest)
                        .and("state").is(ProcessingMessageRecord.STATE_DISPATCHING)),
                new Update().set("updatedAt", java.time.Instant.now()),
                ProcessingMessageRecord.class,
                ReliableMessageCollections.PROCESSING_LOG
        ).getMatchedCount() > 0;
    }

    @Override
    public void deleteProcessingRecord(String digest) {
        Query query = Query.query(Criteria.where("_id").is(digest));
        mongoTemplate.remove(query, ProcessingMessageRecord.class, ReliableMessageCollections.PROCESSING_LOG);
    }

    @Override
    public void saveArchivedRecord(ArchivedMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.ARCHIVED_LOG);
    }

    @Override
    public void saveDeadRecord(DeadMessageRecord record) {
        mongoTemplate.save(record, ReliableMessageCollections.DEAD_LOG);
    }

    @Override
    public List<ProcessingMessageRecord> findCompensationCandidates(int limit) {
        Query query = Query.query(Criteria.where("status").in(
                        ReliableMessageStatus.READY,
                        ReliableMessageStatus.FAIL,
                        ReliableMessageStatus.COMPENSATE))
                .with(Sort.by(Sort.Direction.ASC, "createdAt"))
                .limit(limit);
        return mongoTemplate.find(query, ProcessingMessageRecord.class, ReliableMessageCollections.PROCESSING_LOG);
    }

    @Override
    public long countProcessingBacklog() {
        return mongoTemplate.count(new Query(), ReliableMessageCollections.PROCESSING_LOG);
    }

    @Override
    public long countCompensationBacklog() {
        Query query = Query.query(Criteria.where("status").in(
                ReliableMessageStatus.READY,
                ReliableMessageStatus.FAIL,
                ReliableMessageStatus.COMPENSATE
        ));
        return mongoTemplate.count(query, ReliableMessageCollections.PROCESSING_LOG);
    }
}
