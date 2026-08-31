package org.dw.reliablemessage.store.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.mongodb.ClientSessionOptions;
import com.mongodb.client.ClientSession;
import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.port.ConsumerParkedRecordQuery;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedReplayCompletionCommand;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.store.mongodb.ConsumerRetryHandoffStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerBlockDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerCommitDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerRetryDocument;

/**
 * MongoDB CommitStore 测试。
 */
class MongoConsumerCommitStoreTest {

    @Test
    void shouldCommitTransactionWhenTransactionalParkedReplayCompletionSucceeds() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoDatabaseFactory databaseFactory = mock(MongoDatabaseFactory.class);
        ClientSession clientSession = mock(ClientSession.class);
        MongoTemplate sessionTemplate = mock(MongoTemplate.class);
        UpdateResult parkedUpdateResult = mock(UpdateResult.class);
        UpdateResult claimUpdateResult = mock(UpdateResult.class);
        when(parkedUpdateResult.getModifiedCount()).thenReturn(1L);
        when(claimUpdateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.getMongoDatabaseFactory()).thenReturn(databaseFactory);
        when(databaseFactory.getSession(any(ClientSessionOptions.class))).thenReturn(clientSession);
        when(mongoTemplate.withSession(clientSession)).thenReturn(sessionTemplate);
        when(sessionTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(parkedUpdateResult);
        when(sessionTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(claimUpdateResult);
        TransactionalConsumerParkedReplayCompletionStrategy completionStrategy = new TransactionalConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-transactional", "claim-transactional", "ops-node", Instant.now()));

        assertThat(completed).isTrue();
        verify(clientSession).startTransaction();
        verify(clientSession).commitTransaction();
        verify(clientSession, never()).abortTransaction();
        verify(clientSession).close();
    }

    @Test
    void shouldSaveConsumerCommitRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerCommitStore consumerStateStore = new MongoConsumerCommitStore(mongoTemplate);
        ConsumerCommitRecord commitRecord = buildCommitRecord("commit-save", ConsumerCommitState.PENDING, 7L);

        consumerStateStore.saveConsumerCommitRecord(commitRecord);

        verify(mongoTemplate).insert(ConsumerCommitDocument.fromRecord(commitRecord));
    }

    @Test
    void shouldMarkConsumerCommitAckedOnlyFromPending() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerCommitDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerCommitStore consumerStateStore = new MongoConsumerCommitStore(mongoTemplate);

        boolean acked = consumerStateStore.markConsumerCommitAcked("commit-acked", Instant.now());

        assertThat(acked).isTrue();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("commit-acked") && query.toString().contains("PENDING")),
                argThat(update -> update.toString().contains("ACKED") && update.toString().contains("ackedAt")),
                eq(ConsumerCommitDocument.class));
    }

    @Test
    void shouldMarkConsumerCommitOffsetSavedOnlyFromAcked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerCommitDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerCommitStore consumerStateStore = new MongoConsumerCommitStore(mongoTemplate);

        boolean saved = consumerStateStore.markConsumerCommitOffsetSaved("commit-offset-saved", Instant.now());

        assertThat(saved).isTrue();
        verify(mongoTemplate).updateFirst(argThat(
                query -> query.toString().contains("commit-offset-saved") && query.toString().contains("ACKED")),
                argThat(update -> update.toString().contains("OFFSET_SAVED")
                        && update.toString().contains("offsetSavedAt")),
                eq(ConsumerCommitDocument.class));
    }

    @Test
    void shouldFindLatestAckedConsumerCommit() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerCommitRecord commitRecord = buildCommitRecord("commit-latest", ConsumerCommitState.ACKED, 9L);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerCommitDocument.class)))
            .thenReturn(ConsumerCommitDocument.fromRecord(commitRecord));
        MongoConsumerCommitStore consumerStateStore = new MongoConsumerCommitStore(mongoTemplate);

        Optional<ConsumerCommitRecord> found = consumerStateStore.findLatestAckedConsumerCommit("topic-commit", 0,
                "group-commit");

        assertThat(found).contains(commitRecord);
        verify(mongoTemplate)
            .findOne(
                    argThat(query -> query.toString().contains("topic-commit")
                            && query.toString().contains("group-commit") && query.toString().contains("ACKED")),
                    eq(ConsumerCommitDocument.class));
    }

    @Test
    void shouldFindLatestAckedCursorCommitByAckedAtWhenOffsetIsMissing() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerCommitRecord commitRecord = new ConsumerCommitRecord("commit-cursor", "topic-commit", 0, "group-commit",
                null, "cursor-9", ConsumerCommitState.ACKED, Instant.now(), Instant.now(), Instant.now(), null);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerCommitDocument.class)))
            .thenReturn(ConsumerCommitDocument.fromRecord(commitRecord));
        MongoConsumerCommitStore consumerStateStore = new MongoConsumerCommitStore(mongoTemplate);

        Optional<ConsumerCommitRecord> found = consumerStateStore.findLatestAckedConsumerCommit("topic-commit", 0,
                "group-commit");

        assertThat(found).contains(commitRecord);
        verify(mongoTemplate).findOne(
                argThat(query -> query.toString().contains("ackedAt") && query.toString().contains("updatedAt")),
                eq(ConsumerCommitDocument.class));
    }

    private ConsumerMessageRecord buildClaim(String id, Instant now) {
        return new ConsumerMessageRecord(id, "digest-" + id, "message-" + id, "topic-" + id, 0, "group-" + id, 1L,
                "KEY-" + id, now, ConsumerMessageState.PROCESSING.name(), now);
    }

    private ConsumerRetryRecord buildRetryRecord(String id, Instant nextRetryAt) {
        Instant now = Instant.now();
        return new ConsumerRetryRecord(id, "claim-" + id, "listener-" + id, "topic-" + id, 0, "group-" + id, 1L,
                "KEY-" + id, "digest-" + id, "message-" + id, "payload-" + id,
                java.util.Map.of("traceparent", "trace-" + id), 2, 3, nextRetryAt, "reliable-message.handle", "boom",
                ConsumerRetryState.WAITING, "", null, now, now);
    }

    private ConsumerCommitRecord buildCommitRecord(String id, ConsumerCommitState state, Long offset) {
        Instant now = Instant.now();
        return new ConsumerCommitRecord(id, "topic-commit", 0, "group-commit", offset, null, state, now, now,
                state == ConsumerCommitState.ACKED ? now : null, null);
    }

    private ConsumerBlockRecord buildBlockRecord(String id, ConsumerBlockState state) {
        Instant now = Instant.now();
        return new ConsumerBlockRecord(id, "claim-" + id, "retry-" + id, "listener-" + id, "topic-" + id, 0,
                "group-" + id, 1L, "KEY-" + id, "digest-" + id, "message-" + id, "reliable-message.handle", "boom",
                state, now, now);
    }

}
