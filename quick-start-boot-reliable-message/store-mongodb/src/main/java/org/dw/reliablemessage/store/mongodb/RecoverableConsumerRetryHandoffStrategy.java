package org.dw.reliablemessage.store.mongodb;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.store.mongodb.document.ConsumerBlockDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerRetryDocument;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * 不依赖 Mongo multi-document transaction 的可恢复 retry handoff 策略。
 * <p>
 * 先通过单文档 CAS 把 claim 切到 RETRY_HANDOFF_PENDING，并在 claim 内嵌 retry/block 快照；
 * pending 本身即为阻断态。随后用确定性 id 幂等保存 retry task 和 block ledger，最后把 claim
 * 切到 RETRY_WAITING。任一步中断后，后续扫描会根据 claim 快照继续补齐。
 */
public class RecoverableConsumerRetryHandoffStrategy implements ConsumerRetryHandoffStrategy {

    private final MongoTemplate mongoTemplate;

    public RecoverableConsumerRetryHandoffStrategy(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean handoff(ConsumerRetryHandoffCommand command) {
        Instant now = command.handoffAt() == null ? Instant.now() : command.handoffAt();
        if (!markClaimPending(command, now)) {
            return false;
        }
        tryFinalizePendingHandoff(command.claimId(), command.retryRecord(), command.blockRecord(), now);
        return true;
    }

    @Override
    public void recoverPendingHandoffs(int limit) {
        Query query = Query.query(Criteria.where("state").is(ConsumerMessageState.RETRY_HANDOFF_PENDING.name()))
                .with(Sort.by(Sort.Direction.ASC, "updatedAt"))
                .limit(Math.max(1, limit));
        List<ConsumerMessageDocument> pendingClaims = mongoTemplate.find(query, ConsumerMessageDocument.class);
        for (ConsumerMessageDocument pendingClaim : pendingClaims) {
            ConsumerRetryRecord retryRecord = pendingClaim.pendingRetryRecordValue();
            ConsumerBlockRecord blockRecord = pendingClaim.pendingBlockRecordValue();
            if (retryRecord == null || blockRecord == null) {
                continue;
            }
            tryFinalizePendingHandoff(pendingClaim.id(), retryRecord, blockRecord, Instant.now());
        }
    }

    @Override
    public Optional<ConsumerBlockRecord> findPendingBlockingRecord(String listenerId,
                                                                   String groupId,
                                                                   String topic,
                                                                   Integer partition) {
        Query query = Query.query(Criteria.where("state").is(ConsumerMessageState.RETRY_HANDOFF_PENDING.name())
                        .and("pendingBlockRecord.listenerId").is(listenerId)
                        .and("pendingBlockRecord.groupId").is(groupId)
                        .and("pendingBlockRecord.topic").is(topic)
                        .and("pendingBlockRecord.partition").is(partition))
                .with(Sort.by(Sort.Direction.ASC, "pendingBlockRecord.offset", "pendingBlockRecord.createdAt"))
                .limit(1);
        return Optional.ofNullable(mongoTemplate.findOne(query, ConsumerMessageDocument.class))
                .map(ConsumerMessageDocument::pendingBlockRecordValue);
    }

    private boolean markClaimPending(ConsumerRetryHandoffCommand command, Instant now) {
        Query query = Query.query(Criteria.where("_id").is(command.claimId())
                .and("state").is(ConsumerMessageState.PROCESSING.name())
                .and("claimOwner").is(command.claimOwner() == null ? "" : command.claimOwner()));
        Update update = new Update()
                .set("state", ConsumerMessageState.RETRY_HANDOFF_PENDING.name())
                .set("updatedAt", now)
                .set("pendingRetryRecord", ConsumerRetryDocument.fromRecord(command.retryRecord()))
                .set("pendingBlockRecord", ConsumerBlockDocument.fromRecord(command.blockRecord()));
        UpdateResult updateResult = mongoTemplate.updateFirst(query, update, ConsumerMessageDocument.class);
        return updateResult.getModifiedCount() > 0;
    }

    private void tryFinalizePendingHandoff(String claimId,
                                           ConsumerRetryRecord retryRecord,
                                           ConsumerBlockRecord blockRecord,
                                           Instant now) {
        try {
            mongoTemplate.save(ConsumerRetryDocument.fromRecord(retryRecord));
            mongoTemplate.save(ConsumerBlockDocument.fromRecord(blockRecord));
            markClaimRetryWaiting(claimId, now);
        } catch (RuntimeException exception) {
            // claim 已处于 RETRY_HANDOFF_PENDING，该状态会阻断后续消费；异常不向上传播，等待恢复扫描补齐。
        }
    }

    private boolean markClaimRetryWaiting(String claimId, Instant now) {
        Query query = Query.query(Criteria.where("_id").is(claimId)
                .and("state").is(ConsumerMessageState.RETRY_HANDOFF_PENDING.name()));
        Update update = new Update()
                .set("state", ConsumerMessageState.RETRY_WAITING.name())
                .set("updatedAt", now == null ? Instant.now() : now)
                .unset("claimOwner")
                .unset("pendingRetryRecord")
                .unset("pendingBlockRecord");
        return mongoTemplate.updateFirst(query, update, ConsumerMessageDocument.class)
                .getModifiedCount() > 0;
    }
}
