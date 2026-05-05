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
 * MongoDB 消费状态存储测试。
 */
class MongoConsumerStateStoreTest {

    @Test
    void shouldReturnAlreadyConsumedWhenExistingClaimIsConsumed() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-consumed", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(new ConsumerMessageRecord(
                        claim.id(),
                        claim.digest(),
                        claim.messageId(),
                        claim.topic(),
                        claim.partition(),
                        claim.groupId(),
                        claim.offset(),
                        claim.messageKey(),
                        claim.createdAt(),
                        ConsumerMessageState.CONSUMED.name(),
                        claim.updatedAt()
                )));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ALREADY_CONSUMED);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsFreshProcessing() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-processing", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(claim));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryWaiting() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-waiting", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_WAITING)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryExhausted() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-exhausted", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_EXHAUSTED)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryHandoffPending() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-handoff-pending", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_HANDOFF_PENDING)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldTakeOverFailedClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-failed", Instant.now());
        ConsumerMessageRecord failedClaim = new ConsumerMessageRecord(
                claim.id(),
                claim.digest(),
                claim.messageId(),
                claim.topic(),
                claim.partition(),
                claim.groupId(),
                claim.offset(),
                claim.messageKey(),
                claim.createdAt(),
                ConsumerMessageState.FAILED.name(),
                claim.updatedAt()
        );
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(failedClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ACQUIRED);
    }

    @Test
    void shouldReturnAlreadyParkedWhenExistingClaimIsParked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-parked", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(new ConsumerMessageRecord(
                        claim.id(),
                        claim.digest(),
                        claim.messageId(),
                        claim.topic(),
                        claim.partition(),
                        claim.groupId(),
                        claim.offset(),
                        claim.messageKey(),
                        claim.createdAt(),
                        ConsumerMessageState.PARKED.name(),
                        claim.updatedAt()
                )));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ALREADY_PARKED);
    }

    @Test
    void shouldTakeOverExpiredProcessingClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        Instant expiredTime = Instant.now().minusSeconds(30);
        ConsumerMessageRecord claim = buildClaim("claim-expired", Instant.now());
        ConsumerMessageRecord expiredClaim = new ConsumerMessageRecord(
                claim.id(),
                claim.digest(),
                claim.messageId(),
                claim.topic(),
                claim.partition(),
                claim.groupId(),
                claim.offset(),
                claim.messageKey(),
                expiredTime,
                ConsumerMessageState.PROCESSING.name(),
                expiredTime
        );
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(expiredClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ACQUIRED);
    }

    @Test
    void shouldRenewProcessingClaimLeaseForOwner() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        Instant renewedAt = Instant.now();
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean renewed = consumerStateStore.renewConsumerMessageClaim("claim-renew", "owner-1", renewedAt);

        assertThat(renewed).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("owner-1")),
                argThat(update -> update.toString().contains("updatedAt")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldNotMarkConsumedWhenClaimOwnerChanged() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean consumed = consumerStateStore.markConsumerMessageConsumed("claim-owned", "stale-owner");

        assertThat(consumed).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("stale-owner")),
                any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldFailWhenMarkConsumedCannotFindClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getMatchedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        assertThatThrownBy(() -> consumerStateStore.markConsumerMessageConsumed("missing-claim"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing-claim");
    }

    @Test
    void shouldCompleteParkedReplayOnlyWhenClaimIsStillParked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult parkedUpdateResult = mock(UpdateResult.class);
        UpdateResult replayUpdateResult = mock(UpdateResult.class);
        when(parkedUpdateResult.getModifiedCount()).thenReturn(1L);
        when(replayUpdateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(parkedUpdateResult);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
                .thenReturn(replayUpdateResult);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy =
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-1", "claim-1", "ops-node", Instant.now()));

        assertThat(completed).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("claim-1")
                        && query.toString().contains(ConsumerMessageState.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerMessageState.CONSUMED.name())),
                eq(ConsumerMessageDocument.class));
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("parked-1")
                        && query.toString().contains("ops-node")
                        && query.toString().contains(ConsumerParkedStatus.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerParkedStatus.REPLAYED.name())),
                eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldNotMarkParkedRecordReplayedWhenParkedClaimChangedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(false);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy =
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-1", "claim-1", "ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldNotMarkParkedClaimConsumedWhenReplayOwnerChanged() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult replayUpdateResult = mock(UpdateResult.class);
        when(replayUpdateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
                .thenReturn(replayUpdateResult);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy =
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-owner-changed", "claim-owner-changed", "stale-ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("parked-owner-changed")
                        && query.toString().contains("stale-ops-node")
                        && query.toString().contains(ConsumerParkedStatus.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerParkedStatus.REPLAYED.name())),
                eq(ConsumerParkedDocument.class));
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldThrowWhenRecoverableParkedReplayClaimChangesAfterParkedRecordCompleted() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult replayUpdateResult = mock(UpdateResult.class);
        UpdateResult claimUpdateResult = mock(UpdateResult.class);
        when(replayUpdateResult.getModifiedCount()).thenReturn(1L);
        when(claimUpdateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
                .thenReturn(replayUpdateResult);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(claimUpdateResult);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy =
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate);

        assertThatThrownBy(() -> completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-half-state", "claim-half-state", "ops-node", Instant.now())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("parked-half-state")
                .hasMessageContaining("claim-half-state");
    }

    @Test
    void shouldDelegateParkedReplayCompletionToConfiguredStrategy() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedReplayCompletionStrategy completionStrategy = mock(ConsumerParkedReplayCompletionStrategy.class);
        when(completionStrategy.complete(any(ConsumerParkedReplayCompletionCommand.class))).thenReturn(true);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(
                mongoTemplate,
                mock(ConsumerRetryHandoffStrategy.class),
                completionStrategy);
        Instant replayedAt = Instant.now();

        boolean completed = consumerStateStore.completeParkedReplay("parked-delegate", "claim-delegate",
                "ops-node", replayedAt);

        assertThat(completed).isTrue();
        verify(completionStrategy).complete(argThat(command -> "parked-delegate".equals(command.parkedId())
                && "claim-delegate".equals(command.claimId())
                && "ops-node".equals(command.replayOwner())
                && replayedAt.equals(command.completedAt())));
        verifyNoInteractions(mongoTemplate);
    }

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
        TransactionalConsumerParkedReplayCompletionStrategy completionStrategy =
                new TransactionalConsumerParkedReplayCompletionStrategy(mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-transactional", "claim-transactional", "ops-node", Instant.now()));

        assertThat(completed).isTrue();
        verify(clientSession).startTransaction();
        verify(clientSession).commitTransaction();
        verify(clientSession, never()).abortTransaction();
        verify(clientSession).close();
    }

    @Test
    void shouldAbortTransactionWhenTransactionalParkedReplayRecordStateDoesNotMatch() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoDatabaseFactory databaseFactory = mock(MongoDatabaseFactory.class);
        ClientSession clientSession = mock(ClientSession.class);
        MongoTemplate sessionTemplate = mock(MongoTemplate.class);
        UpdateResult parkedUpdateResult = mock(UpdateResult.class);
        when(parkedUpdateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.getMongoDatabaseFactory()).thenReturn(databaseFactory);
        when(databaseFactory.getSession(any(ClientSessionOptions.class))).thenReturn(clientSession);
        when(mongoTemplate.withSession(clientSession)).thenReturn(sessionTemplate);
        when(sessionTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
                .thenReturn(parkedUpdateResult);
        TransactionalConsumerParkedReplayCompletionStrategy completionStrategy =
                new TransactionalConsumerParkedReplayCompletionStrategy(mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-transactional-miss", "claim-transactional-miss", "ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(clientSession).startTransaction();
        verify(clientSession).abortTransaction();
        verify(clientSession, never()).commitTransaction();
        verify(sessionTemplate, never()).updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class));
        verify(clientSession).close();
    }

    @Test
    void shouldPromoteExistingClaimToParkedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerMessageRecord existing = buildClaim("claim-existing-park", Instant.now().minusSeconds(10));
        ConsumerMessageRecord latest = buildClaim("claim-existing-park", Instant.now());
        when(mongoTemplate.findById(existing.id(), ConsumerMessageDocument.class))
                .thenReturn(ConsumerMessageDocument.fromRecord(existing));

        consumerStateStore.parkConsumerMessageRecord(latest);

        verify(mongoTemplate).save(argThat((ConsumerMessageDocument document) ->
                ConsumerMessageState.PARKED.name().equals(document.state())
                        && existing.id().equals(document.id())));
    }

    @Test
    void shouldInsertParkedClaimWhenClaimDoesNotExist() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerMessageRecord claim = buildClaim("claim-insert-park", Instant.now());
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
                .thenReturn(null);

        consumerStateStore.parkConsumerMessageRecord(claim);

        verify(mongoTemplate).save(argThat((ConsumerMessageDocument document) ->
                ConsumerMessageState.PARKED.name().equals(document.state())
                        && claim.id().equals(document.id())));
    }

    @Test
    void shouldSaveParkedRecordIntoDedicatedCollection() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord(
                "parked-1",
                "claim-1",
                "digest-1",
                "message-1",
                "topic-1",
                0,
                "group-1",
                1L,
                "listener-1",
                "ORD-1",
                "TYPE",
                "DEFAULT",
                "reliable-message.handle",
                "boom",
                "{}",
                "traceparent-value",
                "tracestate-value",
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
                Instant.now()
        );

        consumerStateStore.saveConsumerParkedRecord(parkedRecord);

        verify(mongoTemplate).save(ConsumerParkedDocument.fromRecord(parkedRecord));
    }

    @Test
    void shouldFindParkedRecordById() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord(
                "parked-find",
                "claim-find",
                "digest-find",
                "message-find",
                "topic-find",
                0,
                "group-find",
                1L,
                "listener-find",
                "ORD-find",
                "TYPE",
                "DEFAULT",
                "reliable-message.handle",
                "boom",
                "{}",
                "",
                "",
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
                Instant.now()
        );
        when(mongoTemplate.findById("parked-find", ConsumerParkedDocument.class))
                .thenReturn(ConsumerParkedDocument.fromRecord(parkedRecord));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        Optional<ConsumerParkedRecord> result = consumerStateStore.findParkedRecord("parked-find");

        assertThat(result).contains(parkedRecord);
    }

    @Test
    void shouldFindParkedRecordsByQuery() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord(
                "parked-list",
                "claim-list",
                "digest-list",
                "message-list",
                "topic-list",
                0,
                "group-list",
                2L,
                "listener-list",
                "ORD-list",
                "TYPE",
                "DEFAULT",
                "reliable-message.handle",
                "boom",
                "{}",
                "",
                "",
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
                Instant.now()
        );
        when(mongoTemplate.find(any(Query.class), eq(ConsumerParkedDocument.class)))
                .thenReturn(List.of(ConsumerParkedDocument.fromRecord(parkedRecord)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        List<ConsumerParkedRecord> result = consumerStateStore.findParkedRecords(
                new ConsumerParkedRecordQuery("digest-list", "listener-list", "group-list", ConsumerParkedStatus.PARKED, 10)
        );

        assertThat(result).containsExactly(parkedRecord);
    }

    @Test
    void shouldAcquireParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean acquired = consumerStateStore.tryAcquireParkedReplay("parked-lease", "ops-node", Instant.now(), Duration.ofMinutes(5));

        assertThat(acquired).isTrue();
    }

    @Test
    void shouldReleaseParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        consumerStateStore.releaseParkedReplay("parked-release", "ops-node");

        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldRenewParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean renewed = consumerStateStore.renewParkedReplay("parked-renew", "ops-node", Instant.now());

        assertThat(renewed).isTrue();
    }

    @Test
    void shouldMarkParkedRecordReplayed() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedDocument.class))
                )
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean replayed = consumerStateStore.markParkedRecordReplayed("parked-replayed", "ops-node", Instant.now());

        assertThat(replayed).isTrue();
    }

    @Test
    void shouldDeleteParkedRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        consumerStateStore.deleteConsumerParkedRecord("parked-delete");

        verify(mongoTemplate).remove(any(Query.class), eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldSaveConsumerRetryRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-save", Instant.now());

        consumerStateStore.saveConsumerRetryRecord(retryRecord);

        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
    }

    @Test
    void shouldHandoffConsumerMessageToRetryWithoutMongoTransaction() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult pendingResult = mock(UpdateResult.class);
        UpdateResult waitingResult = mock(UpdateResult.class);
        when(pendingResult.getModifiedCount()).thenReturn(1L);
        when(waitingResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(pendingResult, waitingResult);
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-handoff", Instant.now());
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-handoff", ConsumerBlockState.ACTIVE);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean handedOff = consumerStateStore.handoffConsumerMessageToRetry(new ConsumerRetryHandoffCommand(
                retryRecord.claimId(),
                "owner-handoff",
                retryRecord,
                blockRecord,
                Instant.now()
        ));

        assertThat(handedOff).isTrue();
        verify(mongoTemplate, never()).getMongoDatabaseFactory();
        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains(retryRecord.claimId())
                        && query.toString().contains("PROCESSING")
                        && query.toString().contains("owner-handoff")),
                argThat(update -> update.toString().contains("RETRY_HANDOFF_PENDING")
                        && update.toString().contains("pendingRetryRecord")
                        && update.toString().contains("pendingBlockRecord")),
                eq(ConsumerMessageDocument.class));
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains(retryRecord.claimId())
                        && query.toString().contains("RETRY_HANDOFF_PENDING")),
                argThat(update -> update.toString().contains("RETRY_WAITING")
                        && update.toString().contains("pendingRetryRecord")
                        && update.toString().contains("pendingBlockRecord")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldDelegateHandoffToConfiguredStrategy() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerRetryHandoffStrategy retryHandoffStrategy = mock(ConsumerRetryHandoffStrategy.class);
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-custom-strategy", Instant.now());
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-custom-strategy", ConsumerBlockState.ACTIVE);
        ConsumerRetryHandoffCommand command = new ConsumerRetryHandoffCommand(
                retryRecord.claimId(),
                "owner-custom-strategy",
                retryRecord,
                blockRecord,
                Instant.now()
        );
        when(retryHandoffStrategy.handoff(command)).thenReturn(true);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate, retryHandoffStrategy);

        boolean handedOff = consumerStateStore.handoffConsumerMessageToRetry(command);

        assertThat(handedOff).isTrue();
        verify(retryHandoffStrategy).handoff(command);
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void shouldKeepRetryHandoffBlockedWhenClaimMovesToPendingButFinalizationFails() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult pendingResult = mock(UpdateResult.class);
        when(pendingResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(pendingResult)
                .thenThrow(new IllegalStateException("finalize down"));
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-handoff-fail", Instant.now());
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-handoff-fail", ConsumerBlockState.ACTIVE);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean handedOff = consumerStateStore.handoffConsumerMessageToRetry(new ConsumerRetryHandoffCommand(
                retryRecord.claimId(),
                "owner-handoff",
                retryRecord,
                blockRecord,
                Instant.now()
        ));

        assertThat(handedOff).isTrue();
        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
    }

    @Test
    void shouldRecoverPendingRetryHandoffBeforeScanningDueRetries() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-pending-scan", Instant.now().minusSeconds(1));
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-pending-scan", ConsumerBlockState.ACTIVE);
        ConsumerMessageDocument pendingClaim = ConsumerMessageDocument.fromRecord(
                buildClaim(retryRecord.claimId(), Instant.now()).withState(ConsumerMessageState.RETRY_HANDOFF_PENDING),
                retryRecord,
                blockRecord
        );
        UpdateResult waitingResult = mock(UpdateResult.class);
        when(waitingResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.find(any(Query.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(List.of(pendingClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(waitingResult);
        when(mongoTemplate.find(any(Query.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(List.of(ConsumerRetryDocument.fromRecord(retryRecord)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        List<ConsumerRetryRecord> dueRecords = consumerStateStore.findDueConsumerRetryRecords(Instant.now(), 10);

        assertThat(dueRecords).containsExactly(retryRecord);
        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
    }

    @Test
    void shouldFindDueWaitingConsumerRetryRecords() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerRetryRecord dueRecord = buildRetryRecord("retry-due", Instant.now().minusSeconds(1));
        when(mongoTemplate.find(any(Query.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(List.of(ConsumerRetryDocument.fromRecord(dueRecord)));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        List<ConsumerRetryRecord> records = consumerStateStore.findDueConsumerRetryRecords(Instant.now(), 10);

        assertThat(records).containsExactly(dueRecord);
        verify(mongoTemplate).find(argThat(query -> query.toString().contains("WAITING")
                        && query.toString().contains("nextRetryAt")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldCheckConsumerMessageRetryWaitingBeforeExecutingRetry() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean waiting = consumerStateStore.isConsumerMessageRetryWaiting("claim-waiting");

        assertThat(waiting).isTrue();
        verify(mongoTemplate).exists(argThat(query -> query.toString().contains("claim-waiting")
                        && query.toString().contains("RETRY_WAITING")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldTreatPendingRetryHandoffAsRetryWaitingForRetryWorker() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean waiting = consumerStateStore.isConsumerMessageRetryWaiting("claim-pending-retry");

        assertThat(waiting).isTrue();
        verify(mongoTemplate).exists(argThat(query -> query.toString().contains("claim-pending-retry")
                        && query.toString().contains("RETRY_HANDOFF_PENDING")
                        && query.toString().contains("RETRY_WAITING")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldAcquireConsumerRetryWithOwnerAndLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        Instant now = Instant.now();

        boolean acquired = consumerStateStore.tryAcquireConsumerRetry("retry-acquire", "owner-1", now, Duration.ofMinutes(5));

        assertThat(acquired).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("retry-acquire")
                        && query.toString().contains("WAITING")),
                argThat(update -> update.toString().contains("PROCESSING")
                        && update.toString().contains("owner-1")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldCompleteConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean completed = consumerStateStore.markConsumerRetryCompleted("retry-complete", "stale-owner", Instant.now());

        assertThat(completed).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("stale-owner")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("COMPLETED")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldRescheduleConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-reschedule-owner", Instant.now().plusSeconds(10));

        boolean rescheduled = consumerStateStore.rescheduleConsumerRetryRecord(retryRecord, "stale-owner");

        assertThat(rescheduled).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("retry-reschedule-owner")
                        && query.toString().contains("stale-owner")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("WAITING")
                        && update.toString().contains("nextRetryAt")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldRenewConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean renewed = consumerStateStore.renewConsumerRetry("retry-renew-owner", "stale-owner", Instant.now());

        assertThat(renewed).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("retry-renew-owner")
                        && query.toString().contains("stale-owner")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("claimOwnerUpdatedAt")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldReleaseConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        consumerStateStore.releaseConsumerRetry("retry-release-owner", "stale-owner");

        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("retry-release-owner")
                        && query.toString().contains("stale-owner")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("WAITING")
                        && update.toString().contains("claimOwner")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldDeleteConsumerRetryRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        consumerStateStore.deleteConsumerRetryRecord("retry-delete");

        verify(mongoTemplate).remove(argThat(query -> query.toString().contains("retry-delete")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldMarkConsumerRetryOrphanedAndClearOwner() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean orphaned = consumerStateStore.markConsumerRetryOrphaned("retry-orphaned", "listener-not-found", Instant.now());

        assertThat(orphaned).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("retry-orphaned")
                        && query.toString().contains("WAITING")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("ORPHANED")
                        && update.toString().contains("reliable-message.retry.orphaned")
                        && update.toString().contains("claimOwner")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldSaveConsumerBlockRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-save", ConsumerBlockState.ACTIVE);

        consumerStateStore.saveConsumerBlockRecord(blockRecord);

        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
    }

    @Test
    void shouldFindBlockingConsumerBlockRecordByPartition() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-active", ConsumerBlockState.ACTIVE);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerBlockDocument.class)))
                .thenReturn(ConsumerBlockDocument.fromRecord(blockRecord));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        Optional<ConsumerBlockRecord> found = consumerStateStore.findBlockingConsumerBlockRecord(
                blockRecord.listenerId(), blockRecord.groupId(), blockRecord.topic(), blockRecord.partition());

        assertThat(found).contains(blockRecord);
        verify(mongoTemplate).findOne(argThat(query -> query.toString().contains("ACTIVE")
                        && query.toString().contains("RETRY_EXHAUSTED")
                        && query.toString().contains(blockRecord.listenerId())
                        && query.toString().contains(blockRecord.groupId())
                        && query.toString().contains(blockRecord.topic())),
                eq(ConsumerBlockDocument.class));
    }

    @Test
    void shouldFindRetryExhaustedConsumerBlockRecordAsBlocking() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-retry-exhausted", ConsumerBlockState.RETRY_EXHAUSTED);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerBlockDocument.class)))
                .thenReturn(ConsumerBlockDocument.fromRecord(blockRecord));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        Optional<ConsumerBlockRecord> found = consumerStateStore.findBlockingConsumerBlockRecord(
                blockRecord.listenerId(), blockRecord.groupId(), blockRecord.topic(), blockRecord.partition());

        assertThat(found).contains(blockRecord);
    }

    @Test
    void shouldDeleteConsumerBlockRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        consumerStateStore.deleteConsumerBlockRecord("block-delete");

        verify(mongoTemplate).remove(argThat(query -> query.toString().contains("block-delete")),
                eq(ConsumerBlockDocument.class));
    }

    @Test
    void shouldMarkConsumerBlockRetryExhausted() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerBlockDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean marked = consumerStateStore.markConsumerBlockRetryExhausted("block-exhausted", Instant.now());

        assertThat(marked).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("block-exhausted")
                        && query.toString().contains("ACTIVE")),
                argThat(update -> update.toString().contains("RETRY_EXHAUSTED")),
                eq(ConsumerBlockDocument.class));
    }

    @Test
    void shouldMarkRetryExhaustedClaimAsBlockedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean marked = consumerStateStore.markConsumerMessageFailedAfterRetry("claim-exhausted", Instant.now());

        assertThat(marked).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("claim-exhausted")
                        && query.toString().contains("RETRY_WAITING")),
                argThat(update -> update.toString().contains("RETRY_EXHAUSTED")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldSaveConsumerCommitRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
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
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean acked = consumerStateStore.markConsumerCommitAcked("commit-acked", Instant.now());

        assertThat(acked).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("commit-acked")
                        && query.toString().contains("PENDING")),
                argThat(update -> update.toString().contains("ACKED")
                        && update.toString().contains("ackedAt")),
                eq(ConsumerCommitDocument.class));
    }

    @Test
    void shouldMarkConsumerCommitOffsetSavedOnlyFromAcked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerCommitDocument.class)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        boolean saved = consumerStateStore.markConsumerCommitOffsetSaved("commit-offset-saved", Instant.now());

        assertThat(saved).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("commit-offset-saved")
                        && query.toString().contains("ACKED")),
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
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        Optional<ConsumerCommitRecord> found = consumerStateStore.findLatestAckedConsumerCommit("topic-commit", 0, "group-commit");

        assertThat(found).contains(commitRecord);
        verify(mongoTemplate).findOne(argThat(query -> query.toString().contains("topic-commit")
                        && query.toString().contains("group-commit")
                        && query.toString().contains("ACKED")),
                eq(ConsumerCommitDocument.class));
    }

    @Test
    void shouldFindLatestAckedCursorCommitByAckedAtWhenOffsetIsMissing() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerCommitRecord commitRecord = new ConsumerCommitRecord("commit-cursor", "topic-commit", 0,
                "group-commit", null, "cursor-9", ConsumerCommitState.ACKED, Instant.now(), Instant.now(), Instant.now(), null);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerCommitDocument.class)))
                .thenReturn(ConsumerCommitDocument.fromRecord(commitRecord));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        Optional<ConsumerCommitRecord> found = consumerStateStore.findLatestAckedConsumerCommit("topic-commit", 0, "group-commit");

        assertThat(found).contains(commitRecord);
        verify(mongoTemplate).findOne(argThat(query -> query.toString().contains("ackedAt")
                        && query.toString().contains("updatedAt")),
                eq(ConsumerCommitDocument.class));
    }

    private ConsumerMessageRecord buildClaim(String id, Instant now) {
        return new ConsumerMessageRecord(
                id,
                "digest-" + id,
                "message-" + id,
                "topic-" + id,
                0,
                "group-" + id,
                1L,
                "KEY-" + id,
                now,
                ConsumerMessageState.PROCESSING.name(),
                now
        );
    }

    private ConsumerRetryRecord buildRetryRecord(String id, Instant nextRetryAt) {
        Instant now = Instant.now();
        return new ConsumerRetryRecord(
                id,
                "claim-" + id,
                "listener-" + id,
                "topic-" + id,
                0,
                "group-" + id,
                1L,
                "KEY-" + id,
                "digest-" + id,
                "message-" + id,
                "payload-" + id,
                java.util.Map.of("traceparent", "trace-" + id),
                2,
                3,
                nextRetryAt,
                "reliable-message.handle",
                "boom",
                ConsumerRetryState.WAITING,
                "",
                null,
                now,
                now
        );
    }

    private ConsumerCommitRecord buildCommitRecord(String id, ConsumerCommitState state, Long offset) {
        Instant now = Instant.now();
        return new ConsumerCommitRecord(
                id,
                "topic-commit",
                0,
                "group-commit",
                offset,
                null,
                state,
                now,
                now,
                state == ConsumerCommitState.ACKED ? now : null,
                null
        );
    }

    private ConsumerBlockRecord buildBlockRecord(String id, ConsumerBlockState state) {
        Instant now = Instant.now();
        return new ConsumerBlockRecord(
                id,
                "claim-" + id,
                "retry-" + id,
                "listener-" + id,
                "topic-" + id,
                0,
                "group-" + id,
                1L,
                "KEY-" + id,
                "digest-" + id,
                "message-" + id,
                "reliable-message.handle",
                "boom",
                state,
                now,
                now
        );
    }
}
