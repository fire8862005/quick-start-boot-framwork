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
 * MongoDB RetryHandoff 测试。
 */
class MongoConsumerRetryHandoffTest {

    @Test
    void shouldReturnInProgressWhenExistingClaimIsRetryHandoffPending() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-retry-handoff-pending", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class)).thenReturn(
                ConsumerMessageDocument.fromRecord(claim.withState(ConsumerMessageState.RETRY_HANDOFF_PENDING)));
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = store.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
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
        MongoConsumerRetryHandoff store = new MongoConsumerRetryHandoff(
                new RecoverableConsumerRetryHandoffStrategy(mongoTemplate));

        boolean handedOff = store.handoffConsumerMessageToRetry(new ConsumerRetryHandoffCommand(retryRecord.claimId(),
                "owner-handoff", retryRecord, blockRecord, Instant.now()));

        assertThat(handedOff).isTrue();
        verify(mongoTemplate, never()).getMongoDatabaseFactory();
        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains(retryRecord.claimId())
                        && query.toString().contains("PROCESSING") && query.toString().contains("owner-handoff")),
                argThat(update -> update.toString().contains("RETRY_HANDOFF_PENDING")
                        && update.toString().contains("pendingRetryRecord")
                        && update.toString().contains("pendingBlockRecord")),
                eq(ConsumerMessageDocument.class));
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains(retryRecord.claimId())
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
        ConsumerRetryHandoffCommand command = new ConsumerRetryHandoffCommand(retryRecord.claimId(),
                "owner-custom-strategy", retryRecord, blockRecord, Instant.now());
        when(retryHandoffStrategy.handoff(command)).thenReturn(true);
        MongoConsumerRetryHandoff store = new MongoConsumerRetryHandoff(retryHandoffStrategy);

        boolean handedOff = store.handoffConsumerMessageToRetry(command);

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
        MongoConsumerRetryHandoff store = new MongoConsumerRetryHandoff(
                new RecoverableConsumerRetryHandoffStrategy(mongoTemplate));

        boolean handedOff = store.handoffConsumerMessageToRetry(new ConsumerRetryHandoffCommand(retryRecord.claimId(),
                "owner-handoff", retryRecord, blockRecord, Instant.now()));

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
                retryRecord, blockRecord);
        UpdateResult waitingResult = mock(UpdateResult.class);
        when(waitingResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.find(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(List.of(pendingClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(waitingResult);
        when(mongoTemplate.find(any(Query.class), eq(ConsumerRetryDocument.class)))
            .thenReturn(List.of(ConsumerRetryDocument.fromRecord(retryRecord)));
        MongoConsumerRetryStore store = new MongoConsumerRetryStore(mongoTemplate,
                new MongoConsumerRetryHandoff(new RecoverableConsumerRetryHandoffStrategy(mongoTemplate)));

        List<ConsumerRetryRecord> dueRecords = store.findDueConsumerRetryRecords(Instant.now(), 10);

        assertThat(dueRecords).containsExactly(retryRecord);
        verify(mongoTemplate).save(ConsumerRetryDocument.fromRecord(retryRecord));
        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
    }

    @Test
    void shouldTreatPendingRetryHandoffAsRetryWaitingForRetryWorker() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.exists(any(Query.class), eq(ConsumerMessageDocument.class))).thenReturn(true);
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        boolean waiting = store.isConsumerMessageRetryWaiting("claim-pending-retry");

        assertThat(waiting).isTrue();
        verify(mongoTemplate).exists(argThat(query -> query.toString().contains("claim-pending-retry")
                && query.toString().contains("RETRY_HANDOFF_PENDING") && query.toString().contains("RETRY_WAITING")),
                eq(ConsumerMessageDocument.class));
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
