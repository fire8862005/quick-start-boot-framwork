package org.dw.reliablemessage.store.mongodb;

import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/**
 * 读取尚未完成 retry handoff 的阻断快照，避免 block Adapter 依赖 handoff Adapter。
 */
public final class MongoPendingHandoffBlockReader {

    private final MongoTemplate mongoTemplate;

    public MongoPendingHandoffBlockReader(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    Optional<ConsumerBlockRecord> findPendingBlockingRecord(String listenerId, String groupId, String topic,
            Integer partition) {
        Query query = Query
            .query(Criteria.where("state")
                .is("RETRY_HANDOFF_PENDING")
                .and("pendingBlockRecord.listenerId")
                .is(listenerId)
                .and("pendingBlockRecord.groupId")
                .is(groupId)
                .and("pendingBlockRecord.topic")
                .is(topic)
                .and("pendingBlockRecord.partition")
                .is(partition))
            .with(Sort.by(Sort.Direction.ASC, "pendingBlockRecord.offset", "pendingBlockRecord.createdAt"))
            .limit(1);
        return Optional.ofNullable(mongoTemplate.findOne(query, ConsumerMessageDocument.class))
            .map(ConsumerMessageDocument::pendingBlockRecordValue);
    }

}
