package org.dw.reliablemessage.store.mongodb.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.dw.reliablemessage.api.port.ConsumerStorageAdapter;
import org.dw.reliablemessage.api.port.ConsumerStorageCapability;
import org.dw.reliablemessage.store.mongodb.MongoConsumerBlockStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerClaimStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerCommitStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerParkedStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerRetryHandoff;
import org.dw.reliablemessage.store.mongodb.MongoConsumerRetryStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerWorkStore;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerRetryHandoffStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerRetryHandoffStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Mongo 存储自动装配测试。
 */
@ExtendWith(OutputCaptureExtension.class)
class MongoReliableMessageStoreAutoConfigurationTest {

    @Test
    void shouldDeclareMongoAdaptersAsOneConsistencyDomain() {
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoConsumerRetryHandoff handoff = configuration
            .mongoConsumerRetryHandoff(mock(org.dw.reliablemessage.store.mongodb.ConsumerRetryHandoffStrategy.class));
        MongoConsumerRetryStore retry = configuration.mongoConsumerRetryStore(mongoTemplate, handoff);
        MongoConsumerParkedStore parked = configuration.mongoConsumerParkedStore(mongoTemplate,
                mock(org.dw.reliablemessage.store.mongodb.ConsumerParkedReplayCompletionStrategy.class));
        MongoConsumerBlockStore block = configuration.mongoConsumerBlockStore(mongoTemplate,
                mock(org.dw.reliablemessage.store.mongodb.MongoPendingHandoffBlockReader.class));

        assertMongoCapabilities(configuration.mongoConsumerClaimStore(mongoTemplate), ConsumerStorageCapability.CLAIM,
                ConsumerStorageCapability.IDEMPOTENCY);
        assertMongoCapabilities(retry, ConsumerStorageCapability.RETRY);
        assertMongoCapabilities(parked, ConsumerStorageCapability.PARKED);
        assertMongoCapabilities(block, ConsumerStorageCapability.BLOCK);
        assertMongoCapabilities(configuration.mongoConsumerCommitStore(mongoTemplate), ConsumerStorageCapability.COMMIT,
                ConsumerStorageCapability.OFFSET);
        assertMongoCapabilities(configuration.mongoConsumerWorkStore(mongoTemplate), ConsumerStorageCapability.WORK);
        assertMongoCapabilities(handoff, ConsumerStorageCapability.RETRY_HANDOFF);
    }

    private void assertMongoCapabilities(ConsumerStorageAdapter adapter, ConsumerStorageCapability... capabilities) {
        assertThat(adapter.providerId()).isEqualTo("mongo");
        assertThat(adapter.capabilities()).containsExactlyInAnyOrder(capabilities);
    }

    @Test
    void shouldUseRecoverableRetryHandoffStrategyByDefault(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        Object retryStrategy = configuration.consumerRetryHandoffStrategy(mock(MongoTemplate.class), properties);
        Object parkedStrategy = configuration.consumerParkedReplayCompletionStrategy(mock(MongoTemplate.class),
                properties);

        assertThat(retryStrategy).isInstanceOf(RecoverableConsumerRetryHandoffStrategy.class);
        assertThat(parkedStrategy).isInstanceOf(RecoverableConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("retry handoff strategy: recoverable")
            .contains("does not require Mongo transaction");
    }

    @Test
    void shouldUseConsistencyModeForBothMongoStateStrategies(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        properties.setConsistencyMode(MongoReliableMessageStoreProperties.ConsistencyMode.TRANSACTIONAL);
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        Object retryStrategy = configuration.consumerRetryHandoffStrategy(mock(MongoTemplate.class), properties);
        Object parkedStrategy = configuration.consumerParkedReplayCompletionStrategy(mock(MongoTemplate.class),
                properties);

        assertThat(retryStrategy).isInstanceOf(TransactionalConsumerRetryHandoffStrategy.class);
        assertThat(parkedStrategy).isInstanceOf(TransactionalConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("Mongo consistency mode: transactional")
            .contains("requires Mongo replica set or sharded cluster transaction support");
    }

    @Test
    void shouldUseTransactionalRetryHandoffStrategyWhenConfigured(CapturedOutput output) {
        MongoReliableMessageStoreProperties properties = new MongoReliableMessageStoreProperties();
        properties.setRetryHandoffStrategy(MongoReliableMessageStoreProperties.RetryHandoffStrategy.TRANSACTIONAL);
        MongoReliableMessageStoreAutoConfiguration configuration = new MongoReliableMessageStoreAutoConfiguration();

        Object retryStrategy = configuration.consumerRetryHandoffStrategy(mock(MongoTemplate.class), properties);
        Object parkedStrategy = configuration.consumerParkedReplayCompletionStrategy(mock(MongoTemplate.class),
                properties);

        assertThat(retryStrategy).isInstanceOf(TransactionalConsumerRetryHandoffStrategy.class);
        assertThat(parkedStrategy).isInstanceOf(RecoverableConsumerParkedReplayCompletionStrategy.class);
        assertThat(output).contains("retry handoff strategy: transactional")
            .contains("requires Mongo replica set or sharded cluster transaction support");
    }

}
