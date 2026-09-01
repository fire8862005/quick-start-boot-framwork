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
 * MongoDB BlockStore 测试。
 */
class MongoConsumerBlockStoreTest {

    @Test
    void shouldSaveConsumerBlockRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerBlockStore store = new MongoConsumerBlockStore(mongoTemplate,
                new MongoPendingHandoffBlockReader(mongoTemplate));
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-save", ConsumerBlockState.ACTIVE);

        store.saveConsumerBlockRecord(blockRecord);

        verify(mongoTemplate).save(ConsumerBlockDocument.fromRecord(blockRecord));
    }

    @Test
    void shouldFindBlockingConsumerBlockRecordByPartition() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-active", ConsumerBlockState.ACTIVE);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerBlockDocument.class)))
            .thenReturn(ConsumerBlockDocument.fromRecord(blockRecord));
        MongoConsumerBlockStore store = new MongoConsumerBlockStore(mongoTemplate,
                new MongoPendingHandoffBlockReader(mongoTemplate));

        Optional<ConsumerBlockRecord> found = store.findBlockingConsumerBlockRecord(blockRecord.listenerId(),
                blockRecord.groupId(), blockRecord.topic(), blockRecord.partition());

        assertThat(found).contains(blockRecord);
        verify(mongoTemplate).findOne(argThat(query -> query.toString().contains("ACTIVE")
                && query.toString().contains("RETRY_EXHAUSTED") && query.toString().contains(blockRecord.listenerId())
                && query.toString().contains(blockRecord.groupId()) && query.toString().contains(blockRecord.topic())),
                eq(ConsumerBlockDocument.class));
    }

    @Test
    void shouldFindRetryExhaustedConsumerBlockRecordAsBlocking() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        ConsumerBlockRecord blockRecord = buildBlockRecord("block-retry-exhausted", ConsumerBlockState.RETRY_EXHAUSTED);
        when(mongoTemplate.findOne(any(Query.class), eq(ConsumerBlockDocument.class)))
            .thenReturn(ConsumerBlockDocument.fromRecord(blockRecord));
        MongoConsumerBlockStore store = new MongoConsumerBlockStore(mongoTemplate,
                new MongoPendingHandoffBlockReader(mongoTemplate));

        Optional<ConsumerBlockRecord> found = store.findBlockingConsumerBlockRecord(blockRecord.listenerId(),
                blockRecord.groupId(), blockRecord.topic(), blockRecord.partition());

        assertThat(found).contains(blockRecord);
    }

    @Test
    void shouldDeleteConsumerBlockRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerBlockStore store = new MongoConsumerBlockStore(mongoTemplate,
                new MongoPendingHandoffBlockReader(mongoTemplate));

        store.deleteConsumerBlockRecord("block-delete");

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
        MongoConsumerBlockStore store = new MongoConsumerBlockStore(mongoTemplate,
                new MongoPendingHandoffBlockReader(mongoTemplate));

        boolean marked = store.markConsumerBlockRetryExhausted("block-exhausted", Instant.now());

        assertThat(marked).isTrue();
        verify(mongoTemplate).updateFirst(
                argThat(query -> query.toString().contains("block-exhausted") && query.toString().contains("ACTIVE")),
                argThat(update -> update.toString().contains("RETRY_EXHAUSTED")), eq(ConsumerBlockDocument.class));
    }

    @Test
    void shouldMarkRetryExhaustedClaimAsBlockedState() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ConsumerMessageDocument.class)))
            .thenReturn(updateResult);
        MongoConsumerClaimStore store = new MongoConsumerClaimStore(mongoTemplate);

        boolean marked = store.markConsumerMessageFailedAfterRetry("claim-exhausted", Instant.now());

        assertThat(marked).isTrue();
        verify(mongoTemplate).updateFirst(argThat(
                query -> query.toString().contains("claim-exhausted") && query.toString().contains("RETRY_WAITING")),
                argThat(update -> update.toString().contains("RETRY_EXHAUSTED")), eq(ConsumerMessageDocument.class));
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
