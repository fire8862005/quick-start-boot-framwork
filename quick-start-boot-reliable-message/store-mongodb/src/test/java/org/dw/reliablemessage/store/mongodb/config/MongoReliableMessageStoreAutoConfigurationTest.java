package org.dw.reliablemessage.store.mongodb.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerStateStore;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerRetryHandoffStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerRetryHandoffStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Mongo 存储自动装配测试。
 */
@ExtendWith(OutputCaptureExtension.class)
class MongoReliableMessageStoreAutoConfigurationTest {

    @Test
    void shouldUseRecoverableRetryHandoffStrategyByDefault(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        ConsumerStateStore stateStore = configuration.consumerStateStore(mock(MongoTemplate.class), properties);

        assertThat(stateStore).isInstanceOf(MongoConsumerStateStore.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "retryHandoffStrategy"))
                .isInstanceOf(RecoverableConsumerRetryHandoffStrategy.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "parkedReplayCompletionStrategy"))
                .isInstanceOf(RecoverableConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("retry handoff strategy: recoverable")
                .contains("does not require Mongo transaction");
    }

    @Test
    void shouldUseConsistencyModeForBothMongoStateStrategies(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        properties.setConsistencyMode(MongoReliableMessageStoreProperties.ConsistencyMode.TRANSACTIONAL);
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        ConsumerStateStore stateStore = configuration.consumerStateStore(mock(MongoTemplate.class), properties);

        assertThat(stateStore).isInstanceOf(MongoConsumerStateStore.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "retryHandoffStrategy"))
                .isInstanceOf(TransactionalConsumerRetryHandoffStrategy.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "parkedReplayCompletionStrategy"))
                .isInstanceOf(TransactionalConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("Mongo consistency mode: transactional")
                .contains("requires Mongo replica set or sharded cluster transaction support");
    }

    @Test
    void shouldUseTransactionalRetryHandoffStrategyWhenConfigured(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        properties.setRetryHandoffStrategy(MongoReliableMessageStoreProperties.RetryHandoffStrategy.TRANSACTIONAL);
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        ConsumerStateStore stateStore = configuration.consumerStateStore(mock(MongoTemplate.class), properties);

        assertThat(stateStore).isInstanceOf(MongoConsumerStateStore.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "retryHandoffStrategy"))
                .isInstanceOf(TransactionalConsumerRetryHandoffStrategy.class);
        assertThat(ReflectionTestUtils.getField(stateStore, "parkedReplayCompletionStrategy"))
                .isInstanceOf(RecoverableConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("retry handoff strategy: transactional")
                .contains("requires Mongo replica set or sharded cluster transaction support");
    }
}
