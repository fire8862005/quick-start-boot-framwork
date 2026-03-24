package org.dw.reliablemessage.store.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/**
 * MongoDB 生产日志存储测试。
 */
class MongoProducerLogStoreTest {

    @Test
    void shouldCountProcessingBacklog() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.count(any(Query.class), eq(ReliableMessageCollections.PROCESSING_LOG)))
                .thenReturn(7L);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        assertThat(producerLogStore.countProcessingBacklog()).isEqualTo(7L);
    }

    @Test
    void shouldCountCompensationBacklog() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.count(any(Query.class), eq(ReliableMessageCollections.PROCESSING_LOG)))
                .thenReturn(4L);
        MongoProducerLogStore producerLogStore = new MongoProducerLogStore(mongoTemplate);

        assertThat(producerLogStore.countCompensationBacklog()).isEqualTo(4L);
    }
}
