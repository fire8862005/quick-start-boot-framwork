package org.dw.reliablemessage.store.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.store.mongodb.document.ConsumerWorkDocument;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * MongoDB 消费执行流水存储测试。
 */
class MongoConsumerWorkStoreTest {

    @Test
    void shouldSaveConsumerWorkRecord() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerWorkStore store = new MongoConsumerWorkStore(mongoTemplate);
        ConsumerWorkRecord record = new ConsumerWorkRecord("work-1", "digest-1", "message-1", "topic-1", 0, "group-1",
                1L, "type", "subtype", "code", "SUCCESS", "{}", Instant.now(), 1, Instant.now());

        store.saveConsumerWorkRecord(record);

        verify(mongoTemplate).save(ConsumerWorkDocument.fromRecord(record));
        assertThat(store).isInstanceOf(org.dw.reliablemessage.api.port.ConsumerWorkStore.class);
    }

}
