package org.dw.reliablemessage.store.mongodb;

import java.time.Instant;

import com.mongodb.ClientSessionOptions;
import com.mongodb.client.ClientSession;
import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.store.mongodb.document.ConsumerBlockDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerRetryDocument;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * 基于 Mongo multi-document transaction 的 retry handoff 策略。
 * <p>
 * 该策略作为内部扩展点保留，适合明确运行在 replica set / sharded cluster 的部署；默认策略仍是
 * RecoverableConsumerRetryHandoffStrategy，避免把 Mongo transaction 作为框架正确性的硬依赖。
 */
public class TransactionalConsumerRetryHandoffStrategy implements ConsumerRetryHandoffStrategy {

    private final MongoTemplate mongoTemplate;

    public TransactionalConsumerRetryHandoffStrategy(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean handoff(ConsumerRetryHandoffCommand command) {
        try (ClientSession session = mongoTemplate.getMongoDatabaseFactory()
            .getSession(ClientSessionOptions.builder().causallyConsistent(true).build())) {
            session.startTransaction();
            try {
                MongoOperations operations = mongoTemplate.withSession(session);
                boolean handedOff = handoff(command, operations);
                session.commitTransaction();
                return handedOff;
            }
            catch (RuntimeException exception) {
                session.abortTransaction();
                throw exception;
            }
        }
    }

    private boolean handoff(ConsumerRetryHandoffCommand command, MongoOperations operations) {
        Instant now = command.handoffAt() == null ? Instant.now() : command.handoffAt();
        UpdateResult claimUpdateResult = operations.updateFirst(
                Query.query(Criteria.where("_id")
                    .is(command.claimId())
                    .and("state")
                    .is(ConsumerMessageState.PROCESSING.name())
                    .and("claimOwner")
                    .is(command.claimOwner() == null ? "" : command.claimOwner())),
                new Update().set("state", ConsumerMessageState.RETRY_WAITING.name()).set("updatedAt", now),
                ConsumerMessageDocument.class);
        if (claimUpdateResult.getModifiedCount() == 0) {
            return false;
        }
        operations.save(ConsumerRetryDocument.fromRecord(command.retryRecord()));
        operations.save(ConsumerBlockDocument.fromRecord(command.blockRecord()));
        return true;
    }

}
