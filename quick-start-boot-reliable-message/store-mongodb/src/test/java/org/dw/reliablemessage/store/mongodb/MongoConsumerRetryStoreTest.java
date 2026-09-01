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
 * MongoDB RetryStore 测试。
 */
class MongoConsumerRetryStoreTest {

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryWaiting() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-waiting", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_WAITING)));
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = store.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryExhausted() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-exhausted", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_EXHAUSTED)));
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = store.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldSaveConsumerRetryRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-save", Instant.now());

        store.saveConsumerRetryRecord(retryRecord);

        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
    }

    @Test
    void shouldFindDueWaitingConsumerRetryRecords() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerRetryRecord dueRecord = buildRetryRecord("retry-due", Instant.now().minusSeconds(1));
        when(mongoTemplate.find(any(Query.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(List.of(ConsumerRetryDocument.fromRecord(dueRecord)));
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        List<ConsumerRetryRecord> records = store.findDueConsumerRetryRecords(Instant.now(), 10);

        assertThat(records).containsExactly(dueRecord);
        verify(mongoTemplate).find(
                argThat(query -> query.toString().contains("WAITING") && query.toString().contains("nextRetryAt")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldCheckConsumerMessageRetryWaitingBeforeExecutingRetry() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        boolean waiting = store.isConsumerMessageRetryWaiting("claim-waiting");

        assertThat(waiting).isTrue();
        verify(mongoTemplate).exists(argThat(
                query -> query.toString().contains("claim-waiting") && query.toString().contains("RETRY_WAITING")),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldAcquireConsumerRetryWithOwnerAndLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));
        Instant now = Instant.now();

        boolean acquired = store.tryAcquireConsumerRetry("retry-acquire", "owner-1", now, Duration.ofMinutes(5));

        assertThat(acquired).isTrue();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("retry-acquire") && query.toString().contains("WAITING")),
                argThat(update -> update.toString().contains("PROCESSING") && update.toString().contains("owner-1")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldCompleteConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        boolean completed = store.markConsumerRetryCompleted("retry-complete", "stale-owner", Instant.now());

        assertThat(completed).isFalse();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("stale-owner") && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("COMPLETED")), eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldRescheduleConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));
        ConsumerRetryRecord retryRecord = buildRetryRecord("retry-reschedule-owner", Instant.now().plusSeconds(10));

        boolean rescheduled = store.rescheduleConsumerRetryRecord(retryRecord, "stale-owner");

        assertThat(rescheduled).isFalse();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("retry-reschedule-owner")
                        && query.toString().contains("stale-owner") && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("WAITING") && update.toString().contains("nextRetryAt")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldRenewConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        boolean renewed = store.renewConsumerRetry("retry-renew-owner", "stale-owner", Instant.now());

        assertThat(renewed).isFalse();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("retry-renew-owner")
                        && query.toString().contains("stale-owner") && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("claimOwnerUpdatedAt")), eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldReleaseConsumerRetryOnlyWhenOwnerMatches() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        store.releaseConsumerRetry("retry-release-owner", "stale-owner");

        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("retry-release-owner")
                        && query.toString().contains("stale-owner") && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("WAITING") && update.toString().contains("claimOwner")),
                eq(ConsumerRetryDocument.class));
    }

    @Test
    void shouldDeleteConsumerRetryRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        store.deleteConsumerRetryRecord("retry-delete");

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
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        boolean orphaned = store.markConsumerRetryOrphaned("retry-orphaned", "listener-not-found", Instant.now());

        assertThat(orphaned).isTrue();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("retry-orphaned") && query.toString().contains("WAITING")
                        && query.toString().contains("PROCESSING")),
                argThat(update -> update.toString().contains("ORPHANED")
                        && update.toString().contains("reliable-message.retry.orphaned")
                        && update.toString().contains("claimOwner")),
                eq(ConsumerRetryDocument.class));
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
