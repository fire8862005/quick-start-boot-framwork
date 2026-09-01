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
 * MongoDB ParkedStore 测试。
 */
class MongoConsumerParkedStoreTest {

    @Test
    void shouldReturnAlreadyParkedWhenExistingClaimIsParked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-parked", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(new ConsumerMessageRecord(claim.id(), claim.digest(),
                    claim.messageId(), claim.topic(), claim.partition(), claim.groupId(), claim.offset(),
                    claim.messageKey(), claim.createdAt(), ConsumerMessageState.PARKED.name(), claim.updatedAt())));
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = store.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ALREADY_PARKED);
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
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy = new RecoverableConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        boolean completed = completionStrategy
            .complete(new ConsumerParkedReplayCompletionCommand("parked-1", "claim-1", "ops-node", Instant.now()));

        assertThat(completed).isTrue();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("claim-1")
                        && query.toString().contains(ConsumerMessageState.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerMessageState.CONSUMED.name())),
                eq(ConsumerMessageDocument.class));
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("parked-1") && query.toString().contains("ops-node")
                        && query.toString().contains(ConsumerParkedStatus.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerParkedStatus.REPLAYED.name())),
                eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldNotMarkParkedRecordReplayedWhenParkedClaimChangedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(false);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy = new RecoverableConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        boolean completed = completionStrategy
            .complete(new ConsumerParkedReplayCompletionCommand("parked-1", "claim-1", "ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldNotMarkParkedClaimConsumedWhenReplayOwnerChanged() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult replayUpdateResult = mock(UpdateResult.class);
        when(replayUpdateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(replayUpdateResult);
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy = new RecoverableConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-owner-changed", "claim-owner-changed", "stale-ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("parked-owner-changed")
                        && query.toString().contains("stale-ops-node")
                        && query.toString().contains(ConsumerParkedStatus.PARKED.name())),
                argThat(update -> update.toString().contains(ConsumerParkedStatus.REPLAYED.name())),
                eq(ConsumerParkedDocument.class));
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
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
        RecoverableConsumerParkedReplayCompletionStrategy completionStrategy = new RecoverableConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        assertThatThrownBy(
                () -> completionStrategy.complete(new ConsumerParkedReplayCompletionCommand("parked-half-state",
                        "claim-half-state", "ops-node", Instant.now())))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("parked-half-state")
            .hasMessageContaining("claim-half-state");
    }

    @Test
    void shouldDelegateParkedReplayCompletionToConfiguredStrategy() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedReplayCompletionStrategy completionStrategy = mock(ConsumerParkedReplayCompletionStrategy.class);
        when(completionStrategy.complete(any(ConsumerParkedReplayCompletionCommand.class))).thenReturn(true);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate, completionStrategy);
        Instant replayedAt = Instant.now();

        boolean completed = store.completeParkedReplay("parked-delegate", "claim-delegate", "ops-node", replayedAt);

        assertThat(completed).isTrue();
        verify(completionStrategy).complete(argThat(
                command -> "parked-delegate".equals(command.parkedId()) && "claim-delegate".equals(command.claimId())
                        && "ops-node".equals(command.replayOwner()) && replayedAt.equals(command.completedAt())));
        verifyNoInteractions(mongoTemplate);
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
        TransactionalConsumerParkedReplayCompletionStrategy completionStrategy = new TransactionalConsumerParkedReplayCompletionStrategy(
                mongoTemplate);

        boolean completed = completionStrategy.complete(new ConsumerParkedReplayCompletionCommand(
                "parked-transactional-miss", "claim-transactional-miss", "ops-node", Instant.now()));

        assertThat(completed).isFalse();
        verify(clientSession).startTransaction();
        verify(clientSession).abortTransaction();
        verify(clientSession, never()).commitTransaction();
        verify(sessionTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
        verify(clientSession).close();
    }

    @Test
    void shouldPromoteExistingClaimToParkedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);
        ConsumerMessageRecord existing = buildClaim("claim-existing-park", Instant.now().minusSeconds(10));
        ConsumerMessageRecord latest = buildClaim("claim-existing-park", Instant.now());
        when(mongoTemplate.findById(existing.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(existing));

        store.parkConsumerMessageRecord(latest);

        verify(mongoTemplate).save(argThat(
                (ConsumerMessageDocument document) -> ConsumerMessageState.PARKED.name().equals(document.state())
                        && existing.id().equals(document.id())));
    }

    @Test
    void shouldInsertParkedClaimWhenClaimDoesNotExist() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);
        ConsumerMessageRecord claim = buildClaim("claim-insert-park", Instant.now());
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class)).thenReturn(null);

        store.parkConsumerMessageRecord(claim);

        verify(mongoTemplate).save(argThat(
                (ConsumerMessageDocument document) -> ConsumerMessageState.PARKED.name().equals(document.state())
                        && claim.id().equals(document.id())));
    }

    @Test
    void shouldSaveParkedRecordIntoDedicatedCollection() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord("parked-1", "claim-1", "digest-1", "message-1",
                "topic-1", 0, "group-1", 1L, "listener-1", "ORD-1", "TYPE", "DEFAULT", "reliable-message.handle",
                "boom", "{}", "traceparent-value", "tracestate-value", "", null, ConsumerParkedStatus.PARKED, null,
                Instant.now());

        store.saveConsumerParkedRecord(parkedRecord);

        verify(mongoTemplate).save(ConsumerParkedDocument.fromRecord(parkedRecord));
    }

    @Test
    void shouldFindParkedRecordById() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord("parked-find", "claim-find", "digest-find",
                "message-find", "topic-find", 0, "group-find", 1L, "listener-find", "ORD-find", "TYPE", "DEFAULT",
                "reliable-message.handle", "boom", "{}", "", "", "", null, ConsumerParkedStatus.PARKED, null,
                Instant.now());
        when(mongoTemplate.findById("parked-find", ConsumerParkedDocument.class))
            .thenReturn(ConsumerParkedDocument.fromRecord(parkedRecord));
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        Optional<ConsumerParkedRecord> result = store.findParkedRecord("parked-find");

        assertThat(result).contains(parkedRecord);
    }

    @Test
    void shouldFindParkedRecordsByQuery() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerParkedRecord parkedRecord = new ConsumerParkedRecord("parked-list", "claim-list", "digest-list",
                "message-list", "topic-list", 0, "group-list", 2L, "listener-list", "ORD-list", "TYPE", "DEFAULT",
                "reliable-message.handle", "boom", "{}", "", "", "", null, ConsumerParkedStatus.PARKED, null,
                Instant.now());
        when(mongoTemplate.find(any(Query.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(List.of(ConsumerParkedDocument.fromRecord(parkedRecord)));
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        List<ConsumerParkedRecord> result = store.findParkedRecords(new ConsumerParkedRecordQuery("digest-list",
                "listener-list", "group-list", ConsumerParkedStatus.PARKED, 10));

        assertThat(result).containsExactly(parkedRecord);
    }

    @Test
    void shouldAcquireParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        boolean acquired = store.tryAcquireParkedReplay("parked-lease", "ops-node", Instant.now(),
                Duration.ofMinutes(5));

        assertThat(acquired).isTrue();
    }

    @Test
    void shouldReleaseParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        store.releaseParkedReplay("parked-release", "ops-node");

        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class));
    }

    @Test
    void shouldRenewParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        boolean renewed = store.renewParkedReplay("parked-renew", "ops-node", Instant.now());

        assertThat(renewed).isTrue();
    }

    @Test
    void shouldMarkParkedRecordReplayed() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerParkedDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        boolean replayed = store.markParkedRecordReplayed("parked-replayed", "ops-node", Instant.now());

        assertThat(replayed).isTrue();
    }

    @Test
    void shouldDeleteParkedRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerParkedStore store = new MongoConsumerParkedStore(mongoTemplate,
                new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate));

        store.deleteConsumerParkedRecord("parked-delete");

        verify(mongoTemplate).remove(any(Query.class), eq(ConsumerParkedDocument.class));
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
