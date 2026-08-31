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
public class MongoConsumerRetryHandoff implements ConsumerRetryHandoff, MongoPendingHandoffRecovery {

    private final ConsumerRetryHandoffStrategy retryHandoffStrategy;

    public MongoConsumerRetryHandoff(MongoTemplate mongoTemplate) {
        this(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate));
    }

    public MongoConsumerRetryHandoff(ConsumerRetryHandoffStrategy retryHandoffStrategy) {
        this.retryHandoffStrategy = retryHandoffStrategy;
    }

    @Override
    public void recoverPendingHandoffs(int limit) {
        retryHandoffStrategy.recoverPendingHandoffs(Math.max(1, limit));
    }

    @Override
    public boolean handoffConsumerMessageToRetry(ConsumerRetryHandoffCommand command) {
        if (command == null || command.retryRecord() == null || command.blockRecord() == null) {
            throw new IllegalArgumentException("retry handoff 命令不能为空");
        }
        return retryHandoffStrategy.handoff(command);
    }

}
