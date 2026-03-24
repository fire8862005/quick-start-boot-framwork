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
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.port.ConsumerParkedRecordQuery;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * MongoDB 消费状态存储测试。
 */
class MongoConsumerStateStoreTest {

    @Test
    void shouldReturnAlreadyConsumedWhenExistingClaimIsConsumed() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-consumed", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(new ConsumerMessageRecord(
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
                ));
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ALREADY_CONSUMED);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageRecord.class), anyString());
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsFreshProcessing() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-processing", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(claim);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageRecord.class), anyString());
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
        when(mongoTemplate.insert(any(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(failedClaim);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ACQUIRED);
    }

    @Test
    void shouldReturnAlreadyParkedWhenExistingClaimIsParked() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-parked", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(new ConsumerMessageRecord(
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
                ));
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
        when(mongoTemplate.insert(any(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(expiredClaim);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim, Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ACQUIRED);
    }

    @Test
    void shouldFailWhenMarkConsumedCannotFindClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getMatchedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageRecord.class), eq(ReliableMessageCollections.CONSUMER_LOG)))
                .thenReturn(updateResult);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);

        assertThatThrownBy(() -> consumerStateStore.markConsumerMessageConsumed("missing-claim"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing-claim");
    }

    @Test
    void shouldPromoteExistingClaimToParkedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerMessageRecord existing = buildClaim("claim-existing-park", Instant.now().minusSeconds(10));
        ConsumerMessageRecord latest = buildClaim("claim-existing-park", Instant.now());
        when(mongoTemplate.findById(existing.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(existing);

        consumerStateStore.parkConsumerMessageRecord(latest);

        verify(mongoTemplate).save(argThat((ConsumerMessageRecord record) ->
                        ConsumerMessageState.PARKED.name().equals(record.state())
                                && existing.id().equals(record.id())),
                eq(ReliableMessageCollections.CONSUMER_LOG));
    }

    @Test
    void shouldInsertParkedClaimWhenClaimDoesNotExist() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerStateStore consumerStateStore = new MongoConsumerStateStore(mongoTemplate);
        ConsumerMessageRecord claim = buildClaim("claim-insert-park", Instant.now());
        when(mongoTemplate.findById(claim.id(), ConsumerMessageRecord.class, ReliableMessageCollections.CONSUMER_LOG))
                .thenReturn(null);

        consumerStateStore.parkConsumerMessageRecord(claim);

        verify(mongoTemplate).save(argThat((ConsumerMessageRecord record) ->
                        ConsumerMessageState.PARKED.name().equals(record.state())
                                && claim.id().equals(record.id())),
                eq(ReliableMessageCollections.CONSUMER_LOG));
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

        verify(mongoTemplate).save(parkedRecord, ReliableMessageCollections.CONSUMER_PARKED_LOG);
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
        when(mongoTemplate.findById("parked-find", ConsumerParkedRecord.class, ReliableMessageCollections.CONSUMER_PARKED_LOG))
                .thenReturn(parkedRecord);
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
        when(mongoTemplate.find(any(Query.class), eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG)))
                .thenReturn(List.of(parkedRecord));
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
                eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG)))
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

        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG));
    }

    @Test
    void shouldRenewParkedReplayLease() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG)))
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
                eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG)))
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

        verify(mongoTemplate).remove(any(Query.class), eq(ConsumerParkedRecord.class), eq(ReliableMessageCollections.CONSUMER_PARKED_LOG));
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
}
