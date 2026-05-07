package org.dw.reliablemessage.store.mongodb.config;

import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.autoconfigure.ReliableMessageConsumerRuntimeCondition;
import org.dw.reliablemessage.core.autoconfigure.ReliableMessageProducerRuntimeCondition;
import org.dw.reliablemessage.store.mongodb.ConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.ConsumerRetryHandoffStrategy;
import org.dw.reliablemessage.store.mongodb.MongoConsumerStateStore;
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
@AutoConfigureAfter({MongoAutoConfiguration.class, MongoDataAutoConfiguration.class})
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
    public ConsumerStateStore consumerStateStore(MongoTemplate mongoTemplate,
                                                  MongoReliableMessageStoreProperties properties) {
        logMongoConsistencyMode(properties);
        ConsumerRetryHandoffStrategy retryHandoffStrategy = retryHandoffStrategy(mongoTemplate, properties);
        ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy = parkedReplayCompletionStrategy(
                mongoTemplate, properties);
        return new MongoConsumerStateStore(mongoTemplate, retryHandoffStrategy, parkedReplayCompletionStrategy);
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

    private ConsumerParkedReplayCompletionStrategy parkedReplayCompletionStrategy(
            MongoTemplate mongoTemplate,
            MongoReliableMessageStoreProperties properties) {
        MongoReliableMessageStoreProperties.ParkedReplayCompletionStrategy strategy =
                properties.getParkedReplayCompletionStrategy();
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
    @ConditionalOnBean({MongoTemplate.class, MongoConverter.class})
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
