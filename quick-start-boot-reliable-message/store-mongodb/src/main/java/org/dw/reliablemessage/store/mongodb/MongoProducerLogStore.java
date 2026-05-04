package org.dw.reliablemessage.store.mongodb;

import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.DeadMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;
import org.dw.reliablemessage.store.mongodb.document.ArchivedMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.DeadMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ProcessingMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ProducerRequestLogDocument;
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
        mongoTemplate.save(ProducerRequestLogDocument.fromRecord(requestLog));
    }

    @Override
    public void saveProcessingRecord(ProcessingMessageRecord record) {
        mongoTemplate.save(ProcessingMessageDocument.fromRecord(record));
    }

    @Override
    public Optional<ProcessingMessageRecord> findProcessingRecord(String digest) {
        return Optional.ofNullable(mongoTemplate.findById(digest, ProcessingMessageDocument.class))
                .map(ProcessingMessageDocument::toRecord);
    }

    @Override
    public void updateProcessingRecord(ProcessingMessageRecord record) {
        mongoTemplate.save(ProcessingMessageDocument.fromRecord(record));
    }

    @Override
    public boolean tryUpdateProcessingRecord(ProcessingMessageRecord current, ProcessingMessageRecord next) {
        Query query = Query.query(Criteria.where("_id").is(current.id())
                .and("status").is(current.status())
                .and("state").is(current.state()));
        if (current.updatedAt() != null) {
            query.addCriteria(Criteria.where("updatedAt").is(current.updatedAt()));
        }
        if (current.retryTimes() != null) {
            query.addCriteria(Criteria.where("retryTimes").is(current.retryTimes()));
        }
        Update update = new Update()
                .set("businessDigest", next.businessDigest())
                .set("messageId", next.messageId())
                .set("version", next.version())
                .set("sourceMessageId", next.sourceMessageId())
                .set("topic", next.topic())
                .set("partition", next.partition())
                .set("offset", next.offset())
                .set("type", next.type())
                .set("subtype", next.subtype())
                .set("messageKey", next.messageKey())
                .set("retryTimes", next.retryTimes())
                .set("dead", next.dead())
                .set("status", next.status())
                .set("state", next.state())
                .set("messageJson", next.messageJson())
                .set("traceParent", next.traceParent())
                .set("traceState", next.traceState())
                .set("readyResendDelay", next.readyResendDelay())
                .set("deadAfter", next.deadAfter())
                .set("maxRetryTimes", next.maxRetryTimes())
                .set("updatedAt", next.updatedAt())
                .set("createdAt", next.createdAt());
        return mongoTemplate.updateFirst(query, update, ProcessingMessageDocument.class)
                .getModifiedCount() > 0;
    }

    @Override
    public boolean touchDispatchingRecord(String digest) {
        return mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(digest)
                        .and("state").is(ProcessingMessageRecord.STATE_DISPATCHING)),
                new Update().set("updatedAt", java.time.Instant.now()),
                ProcessingMessageDocument.class
        ).getMatchedCount() > 0;
    }

    @Override
    public void deleteProcessingRecord(String digest) {
        Query query = Query.query(Criteria.where("_id").is(digest));
        mongoTemplate.remove(query, ProcessingMessageDocument.class);
    }

    @Override
    public void saveArchivedRecord(ArchivedMessageRecord record) {
        mongoTemplate.save(ArchivedMessageDocument.fromRecord(record));
    }

    @Override
    public void saveDeadRecord(DeadMessageRecord record) {
        mongoTemplate.save(DeadMessageDocument.fromRecord(record));
    }

    @Override
    public List<ProcessingMessageRecord> findCompensationCandidates(int limit) {
        Query query = Query.query(Criteria.where("status").in(
                        ReliableMessageStatus.READY,
                        ReliableMessageStatus.FAIL,
                        ReliableMessageStatus.COMPENSATE))
                .with(Sort.by(Sort.Direction.ASC, "createdAt"))
                .limit(limit);
        return mongoTemplate.find(query, ProcessingMessageDocument.class).stream()
                .map(ProcessingMessageDocument::toRecord)
                .toList();
    }

    @Override
    public long countProcessingBacklog() {
        return mongoTemplate.count(new Query(), ProcessingMessageDocument.class);
    }

    @Override
    public long countCompensationBacklog() {
        Query query = Query.query(Criteria.where("status").in(
                ReliableMessageStatus.READY,
                ReliableMessageStatus.FAIL,
                ReliableMessageStatus.COMPENSATE
        ));
        return mongoTemplate.count(query, ProcessingMessageDocument.class);
    }
}
