package org.dw.reliablemessage.store.mongodb.config;

import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.autoconfigure.ReliableMessageConsumerRuntimeCondition;
import org.dw.reliablemessage.core.autoconfigure.ReliableMessageProducerRuntimeCondition;
import org.dw.reliablemessage.store.mongodb.ConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.ConsumerRetryHandoffStrategy;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerIdempotencyStore;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerBlockStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerClaimStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerCommitStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerParkedStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerRetryHandoff;
import org.dw.reliablemessage.store.mongodb.MongoConsumerRetryStore;
import org.dw.reliablemessage.store.mongodb.MongoConsumerWorkStore;
import org.dw.reliablemessage.store.mongodb.MongoPendingHandoffBlockReader;
import org.dw.reliablemessage.store.mongodb.MongoProducerLogStore;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerRetryHandoffStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerRetryHandoffStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * MongoDB 默认存储自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter({ MongoAutoConfiguration.class, MongoDataAutoConfiguration.class })
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(MongoReliableMessageStoreProperties.class)
public class MongoReliableMessageStoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(MongoReliableMessageStoreAutoConfiguration.class);

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ProducerStarterCondition.class)
    public ProducerLogStore producerLogStore(MongoTemplate mongoTemplate) {
        return new MongoProducerLogStore(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public ConsumerRetryHandoffStrategy consumerRetryHandoffStrategy(MongoTemplate mongoTemplate,
            MongoReliableMessageStoreProperties properties) {
        logMongoConsistencyMode(properties);
        return retryHandoffStrategy(mongoTemplate, properties);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public ConsumerParkedReplayCompletionStrategy consumerParkedReplayCompletionStrategy(MongoTemplate mongoTemplate,
            MongoReliableMessageStoreProperties properties) {
        return parkedReplayCompletionStrategy(mongoTemplate, properties);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoPendingHandoffBlockReader mongoPendingHandoffBlockReader(MongoTemplate mongoTemplate) {
        return new MongoPendingHandoffBlockReader(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerClaimStore mongoConsumerClaimStore(MongoTemplate mongoTemplate) {
        return new MongoConsumerClaimStore(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerRetryHandoff mongoConsumerRetryHandoff(ConsumerRetryHandoffStrategy retryHandoffStrategy) {
        return new MongoConsumerRetryHandoff(retryHandoffStrategy);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerRetryStore mongoConsumerRetryStore(MongoTemplate mongoTemplate,
            MongoConsumerRetryHandoff pendingHandoffRecovery) {
        return new MongoConsumerRetryStore(mongoTemplate, pendingHandoffRecovery);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerParkedStore mongoConsumerParkedStore(MongoTemplate mongoTemplate,
            ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy) {
        return new MongoConsumerParkedStore(mongoTemplate, parkedReplayCompletionStrategy);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerBlockStore mongoConsumerBlockStore(MongoTemplate mongoTemplate,
            MongoPendingHandoffBlockReader pendingHandoffBlockReader) {
        return new MongoConsumerBlockStore(mongoTemplate, pendingHandoffBlockReader);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerCommitStore mongoConsumerCommitStore(MongoTemplate mongoTemplate) {
        return new MongoConsumerCommitStore(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    @Conditional(ConsumerStarterCondition.class)
    public MongoConsumerWorkStore mongoConsumerWorkStore(MongoTemplate mongoTemplate) {
        return new MongoConsumerWorkStore(mongoTemplate);
    }

    private void logMongoConsistencyMode(MongoReliableMessageStoreProperties properties) {
        MongoReliableMessageStoreProperties.ConsistencyMode consistencyMode = properties.getConsistencyMode();
        if (consistencyMode == MongoReliableMessageStoreProperties.ConsistencyMode.TRANSACTIONAL) {
            log.warn("Reliable message Mongo consistency mode: transactional; "
                    + "default state transition strategies require Mongo replica set or sharded cluster transaction support.");
            return;
        }
        log.info("Reliable message Mongo consistency mode: recoverable; "
                + "default state transition strategies do not require Mongo transaction or replica set support.");
    }

    private ConsumerRetryHandoffStrategy retryHandoffStrategy(MongoTemplate mongoTemplate,
            MongoReliableMessageStoreProperties properties) {
        MongoReliableMessageStoreProperties.RetryHandoffStrategy strategy = properties.getRetryHandoffStrategy();
        if (strategy == MongoReliableMessageStoreProperties.RetryHandoffStrategy.TRANSACTIONAL) {
            log.warn("Reliable message Mongo retry handoff strategy: transactional; "
                    + "requires Mongo replica set or sharded cluster transaction support.");
            return new TransactionalConsumerRetryHandoffStrategy(mongoTemplate);
        }
        log.info("Reliable message Mongo retry handoff strategy: recoverable; "
                + "does not require Mongo transaction or replica set support.");
        return new RecoverableConsumerRetryHandoffStrategy(mongoTemplate);
    }

    private ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy(MongoTemplate mongoTemplate,
            MongoReliableMessageStoreProperties properties) {
        MongoReliableMessageStoreProperties.ParkedReplayCompletionStrategy strategy = properties
            .getParkedReplayCompletionStrategy();
        if (strategy == MongoReliableMessageStoreProperties.ParkedReplayCompletionStrategy.TRANSACTIONAL) {
            log.warn("Reliable message Mongo parked replay completion strategy: transactional; "
                    + "requires Mongo replica set or sharded cluster transaction support.");
            return new TransactionalConsumerParkedReplayCompletionStrategy(mongoTemplate);
        }
        log.info("Reliable message Mongo parked replay completion strategy: recoverable; "
                + "does not require Mongo transaction or replica set support.");
        return new RecoverableConsumerParkedReplayCompletionStrategy(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean({ MongoTemplate.class, MongoConverter.class })
    @ConditionalOnMissingBean
    public MongoReliableMessageIndexInitializer mongoReliableMessageIndexInitializer(MongoTemplate mongoTemplate,
            MongoConverter mongoConverter) {
        return new MongoReliableMessageIndexInitializer(mongoTemplate, mongoConverter);
    }

    static class ProducerStarterCondition extends ReliableMessageProducerRuntimeCondition {

    }

    static class ConsumerStarterCondition extends ReliableMessageConsumerRuntimeCondition {

    }

}
