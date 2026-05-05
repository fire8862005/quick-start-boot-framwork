package org.dw.reliablemessage.store.mongodb;

import java.time.Instant;

import com.mongodb.ClientSessionOptions;
import com.mongodb.client.ClientSession;

import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedReplayCompletionCommand;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * 基于 Mongo multi-document transaction 的停车场回放完成策略。
 * <p>
 * 该策略要求 Mongo 部署支持事务。任一步状态 CAS 失败都会 abort transaction 并返回 false，避免调用方误以为
 * 停车记录和原 claim 已共同进入完成态。
 */
public class TransactionalConsumerParkedReplayCompletionStrategy implements ConsumerParkedReplayCompletionStrategy {

    private final MongoTemplate mongoTemplate;

    public TransactionalConsumerParkedReplayCompletionStrategy(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean complete(ConsumerParkedReplayCompletionCommand command) {
        try (ClientSession session = mongoTemplate.getMongoDatabaseFactory()
                .getSession(ClientSessionOptions.builder().causallyConsistent(true).build())) {
            session.startTransaction();
            try {
                MongoOperations operations = mongoTemplate.withSession(session);
                boolean completed = complete(command, operations);
                if (completed) {
                    session.commitTransaction();
                    return true;
                }
                session.abortTransaction();
                return false;
            } catch (RuntimeException exception) {
                session.abortTransaction();
                throw exception;
            }
        }
    }

    private boolean complete(ConsumerParkedReplayCompletionCommand command, MongoOperations operations) {
        Instant now = command.completedAt() == null ? Instant.now() : command.completedAt();
        boolean parkedReplayed = operations.updateFirst(
                        Query.query(Criteria.where("_id").is(command.parkedId())
                                .and("status").is(ConsumerParkedStatus.PARKED.name())
                                .and("replayOwner").is(command.replayOwner())),
                        new Update()
                                .set("status", ConsumerParkedStatus.REPLAYED.name())
                                .set("replayedAt", now)
                                .unset("replayOwner")
                                .unset("replayStartedAt"),
                        ConsumerParkedDocument.class)
                .getModifiedCount() > 0;
        if (!parkedReplayed) {
            return false;
        }
        return operations.updateFirst(
                        Query.query(Criteria.where("_id").is(command.claimId())
                                .and("state").is(ConsumerMessageState.PARKED.name())),
                        new Update()
                                .set("state", ConsumerMessageState.CONSUMED.name())
                                .set("updatedAt", now),
                        ConsumerMessageDocument.class)
                .getModifiedCount() > 0;
    }
}
