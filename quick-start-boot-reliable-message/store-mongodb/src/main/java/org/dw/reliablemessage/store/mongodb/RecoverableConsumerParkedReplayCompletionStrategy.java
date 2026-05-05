package org.dw.reliablemessage.store.mongodb;

import java.time.Instant;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedReplayCompletionCommand;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * 不依赖 Mongo multi-document transaction 的停车场回放完成策略。
 * <p>
 * 该策略先确认 claim 仍处于 PARKED，再按 parkedId + replayOwner 完成停车记录，最后把 claim 切到
 * CONSUMED。它不承诺两个集合的物理原子性，但会避免在 owner/state 已变化时静默覆盖 claim。
 */
public class RecoverableConsumerParkedReplayCompletionStrategy implements ConsumerParkedReplayCompletionStrategy {

    private final MongoTemplate mongoTemplate;

    public RecoverableConsumerParkedReplayCompletionStrategy(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean complete(ConsumerParkedReplayCompletionCommand command) {
        Instant now = command.completedAt() == null ? Instant.now() : command.completedAt();
        if (!isClaimStillParked(command.claimId())) {
            return false;
        }
        if (!markParkedRecordReplayed(command.parkedId(), command.replayOwner(), now)) {
            return false;
        }
        if (!markClaimConsumed(command.claimId(), now)) {
            throw new IllegalStateException("停车记录已完成，但停车 claim 状态已变化: parkedId="
                    + command.parkedId() + ", claimId=" + command.claimId());
        }
        return true;
    }

    private boolean isClaimStillParked(String claimId) {
        return mongoTemplate.exists(claimParkedQuery(claimId), ConsumerMessageDocument.class);
    }

    private boolean markParkedRecordReplayed(String parkedId, String replayOwner, Instant replayedAt) {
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

    private boolean markClaimConsumed(String claimId, Instant completedAt) {
        UpdateResult claimUpdateResult = mongoTemplate.updateFirst(
                claimParkedQuery(claimId),
                new Update()
                        .set("state", ConsumerMessageState.CONSUMED.name())
                        .set("updatedAt", completedAt),
                ConsumerMessageDocument.class
        );
        return claimUpdateResult.getModifiedCount() > 0;
    }

    private Query claimParkedQuery(String claimId) {
        return Query.query(Criteria.where("_id").is(claimId)
                .and("state").is(ConsumerMessageState.PARKED.name()));
    }
}
