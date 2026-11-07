package org.dw.reliablemessage.store.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import com.mongodb.client.result.UpdateResult;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.store.mongodb.document.ProcessingMessageDocument;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * MongoDB 生产日志存储测试。
 */
class MongoProducerLogStoreTest {

    @Test
    void shouldScanUnfinishedTerminalMigrations() {
        MongoTemplate template = mock(MongoTemplate.class);
        when(template.find(any(Query.class), eq(ProcessingMessageDocument.class))).thenReturn(java.util.List.of());
        MongoProducerLogStore store = new MongoProducerLogStore(template);

        store.findCompensationCandidates(20);

        ArgumentCaptor<Query> scan = ArgumentCaptor.forClass(Query.class);
        verify(template).find(scan.capture(), eq(ProcessingMessageDocument.class));
        org.bson.Document status = (org.bson.Document) scan.getValue().getQueryObject().get("status");
        assertThat(status.getList("$in", ReliableMessageStatus.class)).contains(ReliableMessageStatus.NORMAL,
                ReliableMessageStatus.DEAD);
    }

    @Test
    void shouldCountProcessingBacklog() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.count(any(Query.class), eq(ProcessingMessageDocument.class))).thenReturn(7L);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        assertThat(producerLogStore.countProcessingBacklog()).isEqualTo(7L);
    }

    @Test
    void shouldCountCompensationBacklog() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.count(any(Query.class), eq(ProcessingMessageDocument.class))).thenReturn(4L);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        assertThat(producerLogStore.countCompensationBacklog()).isEqualTo(4L);
    }

    @Test
    void shouldCompareAndSetProcessingRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ProcessingMessageDocument.class)))
            .thenReturn(updateResult);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        boolean updated = producerLogStore.tryUpdateProcessingRecord(buildRecord("digest-a"),
                buildRecord("digest-a").withRetryStatus(1));

        assertThat(updated).isTrue();
    }

    @Test
    void shouldReturnFalseWhenCompareAndSetSnapshotMismatch() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ProcessingMessageDocument.class)))
            .thenReturn(updateResult);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        boolean updated = producerLogStore.tryUpdateProcessingRecord(buildRecord("digest-b"),
                buildRecord("digest-b").withRetryStatus(1));

        assertThat(updated).isFalse();
    }

    @Test
    void shouldPersistCompensationSnapshotWhenCompareAndSetProcessingRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(ProcessingMessageDocument.class)))
            .thenReturn(updateResult);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);
        ProcessingMessageRecord current = buildRecord("digest-c");
        ProcessingMessageRecord next = current.withCompensationProfile(Duration.ofSeconds(45), Duration.ofHours(2), 9);

        boolean updated = producerLogStore.tryUpdateProcessingRecord(current, next);

        assertThat(updated).isTrue();
        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateFirst(any(Query.class), updateCaptor.capture(),
                eq(ProcessingMessageDocument.class));
        org.bson.Document setDocument = Assertions.assertInstanceOf(org.bson.Document.class,
                updateCaptor.getValue().getUpdateObject().get("$set"));
        assertThat(setDocument.get("readyResendDelay")).isEqualTo(Duration.ofSeconds(45));
        assertThat(setDocument.get("deadAfter")).isEqualTo(Duration.ofHours(2));
        assertThat(setDocument.get("maxRetryTimes")).isEqualTo(9);
    }

    private ProcessingMessageRecord buildRecord(String digest) {
        Instant now = Instant.now();
        return new ProcessingMessageRecord(digest, "biz-" + digest, "message-" + digest, 0, "message-" + digest,
                "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", "", "", now, now.minusSeconds(5));
    }

}
