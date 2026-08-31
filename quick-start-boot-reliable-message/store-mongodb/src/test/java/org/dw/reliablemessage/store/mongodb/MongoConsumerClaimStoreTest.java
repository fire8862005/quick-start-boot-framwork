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
 * MongoDB ClaimStore 测试。
 */
class MongoConsumerClaimStoreTest {

    @Test
    void shouldReturnAlreadyConsumedWhenExistingClaimIsConsumed() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-consumed", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(new ConsumerMessageRecord(claim.id(), claim.digest(),
                    claim.messageId(), claim.topic(), claim.partition(), claim.groupId(), claim.offset(),
                    claim.messageKey(), claim.createdAt(), ConsumerMessageState.CONSUMED.name(), claim.updatedAt())));
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim,
                Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ALREADY_CONSUMED);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldReturnInProgressWhenExistingClaimIsFreshProcessing() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-processing", Instant.now());
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(claim));
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim,
                Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.IN_PROGRESS);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldTakeOverFailedClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerMessageRecord claim = buildClaim("claim-failed", Instant.now());
        ConsumerMessageRecord failedClaim = new ConsumerMessageRecord(claim.id(), claim.digest(), claim.messageId(),
                claim.topic(), claim.partition(), claim.groupId(), claim.offset(), claim.messageKey(),
                claim.createdAt(), ConsumerMessageState.FAILED.name(), claim.updatedAt());
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(failedClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim,
                Duration.ofSeconds(5));

        assertThat(claimResult).isEqualTo(ConsumerMessageClaimResult.ACQUIRED);
    }

    @Test
    void shouldTakeOverExpiredProcessingClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        Instant expiredTime = Instant.now().minusSeconds(30);
        ConsumerMessageRecord claim = buildClaim("claim-expired", Instant.now());
        ConsumerMessageRecord expiredClaim = new ConsumerMessageRecord(claim.id(), claim.digest(), claim.messageId(),
                claim.topic(), claim.partition(), claim.groupId(), claim.offset(), claim.messageKey(), expiredTime,
                ConsumerMessageState.PROCESSING.name(), expiredTime);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.insert(any(ConsumerMessageDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        when(mongoTemplate.findById(claim.id(), ConsumerMessageDocument.class))
            .thenReturn(ConsumerMessageDocument.fromRecord(expiredClaim));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(claim,
                Duration.ofSeconds(5));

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
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        boolean renewed = consumerStateStore.renewConsumerMessageClaim("claim-renew", "owner-1", renewedAt);

        assertThat(renewed).isTrue();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("owner-1")),
                argThat(update -> update.toString().contains("updatedAt")), eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldNotMarkConsumedWhenClaimOwnerChanged() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        boolean consumed = consumerStateStore.markConsumerMessageConsumed("claim-owned", "stale-owner");

        assertThat(consumed).isFalse();
        verify(mongoTemplate).updateFirst(argThat(query -> query.toString().contains("stale-owner")), any(Update.class),
                eq(ConsumerMessageDocument.class));
    }

    @Test
    void shouldFailWhenMarkConsumedCannotFindClaim() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getMatchedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerClaimStore consumerStateStore = new MongoConsumerClaimStore(mongoTemplate);

        assertThatThrownBy(() -> consumerStateStore.markConsumerMessageConsumed("missing-claim"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("missing-claim");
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
