package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.gateway.DefaultReliableMessageGateway;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.lock.redisson.RedissonDistributedExecutionLock;
import org.dw.reliablemessage.store.mongodb.MongoConsumerStateStore;
import org.dw.reliablemessage.store.mongodb.MongoProducerLogStore;
import org.dw.reliablemessage.transport.kafka.KafkaMessageTransportSender;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * 可靠消息自动装配。
 */
@AutoConfiguration(after = {
        KafkaAutoConfiguration.class,
        MongoAutoConfiguration.class,
        MongoDataAutoConfiguration.class
})
@EnableConfigurationProperties(ReliableMessageProperties.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReliableMessageAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageDigestGenerator reliableMessageDigestGenerator(ObjectMapper objectMapper) {
        return new ReliableMessageDigestGenerator(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageNormalizer reliableMessageNormalizer(ReliableMessageDigestGenerator digestGenerator,
                                                               ReliableMessageProperties properties) {
        return new ReliableMessageNormalizer(digestGenerator, properties.getSourceSystem());
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageRecordFactory reliableMessageRecordFactory(ReliableMessageDigestGenerator digestGenerator) {
        return new ReliableMessageRecordFactory(digestGenerator);
    }

    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean
    public MessageTransportSender reliableKafkaTransportSender(KafkaTemplate<String, String> kafkaTemplate,
                                                               ReliableMessageDigestGenerator digestGenerator) {
        return new KafkaMessageTransportSender(kafkaTemplate, digestGenerator);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    public ProducerLogStore producerLogStore(MongoTemplate mongoTemplate) {
        return new MongoProducerLogStore(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(MongoTemplate.class)
    @ConditionalOnMissingBean
    public ConsumerStateStore consumerStateStore(MongoTemplate mongoTemplate) {
        return new MongoConsumerStateStore(mongoTemplate);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    public DistributedExecutionLock distributedExecutionLock(RedissonClient redissonClient) {
        return new RedissonDistributedExecutionLock(redissonClient);
    }

    @Bean("reliableMessageBusinessExecutor")
    @ConditionalOnMissingBean(name = "reliableMessageBusinessExecutor")
    public ExecutorService reliableMessageBusinessExecutor(ReliableMessageProperties properties) {
        return Executors.newFixedThreadPool(properties.getConsumer().getBusinessExecutorThreads(), runnable -> {
            Thread thread = new Thread(runnable, "reliable-message-business");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean("reliableMessageCompensationScheduler")
    @ConditionalOnMissingBean(name = "reliableMessageCompensationScheduler")
    public ScheduledExecutorService reliableMessageCompensationScheduler() {
        return Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "reliable-message-compensation");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageDispatcher reliableMessageDispatcher(MessageTransportSender transportSender,
                                                               ProducerLogStore producerLogStore,
                                                               ReliableMessageNormalizer normalizer,
                                                               ReliableMessageDigestGenerator digestGenerator,
                                                               ReliableMessageRecordFactory recordFactory,
                                                               ReliableMessageProperties properties) {
        return new ReliableMessageDispatcher(
                transportSender,
                producerLogStore,
                normalizer,
                digestGenerator,
                recordFactory,
                properties.getProducer().getSyncTimeout()
        );
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageGateway reliableMessageGateway(ReliableMessageDispatcher dispatcher,
                                                         ReliableMessageProperties properties) {
        return new DefaultReliableMessageGateway(dispatcher, properties.getProducer().getSyncTimeout());
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageListenerRegistrar reliableMessageListenerRegistrar(ApplicationContext applicationContext) {
        return new ReliableMessageListenerRegistrar(applicationContext);
    }

    @Bean
    @ConditionalOnMissingBean
    public ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator(
                                                                   ObjectProvider<ConsumerFactory<String, String>> consumerFactoryProvider,
                                                                   ObjectProvider<ConsumerStateStore> consumerStateStoreProvider,
                                                                   ReliableMessageDigestGenerator digestGenerator,
                                                                   ReliableMessageRecordFactory recordFactory,
                                                                   ExecutorService reliableMessageBusinessExecutor,
                                                                   ReliableMessageProperties properties) {
        return new ConsumerRuntimeOrchestrator(
                consumerFactoryProvider.getIfAvailable(),
                consumerStateStoreProvider.getIfAvailable(),
                digestGenerator,
                recordFactory,
                reliableMessageBusinessExecutor,
                properties.getConsumer().getDefaultTimeout(),
                properties.getConsumer().getPollTimeout(),
                properties.getConsumer().getBatchCommitSize()
        );
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "quick.reliable-message.compensation", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ReliableMessageCompensationService reliableMessageCompensationService(ProducerLogStore producerLogStore,
                                                                                 DistributedExecutionLock distributedExecutionLock,
                                                                                 ReliableMessageDispatcher dispatcher,
                                                                                 ReliableMessageRecordFactory recordFactory,
                                                                                 ReliableMessageProperties properties) {
        return new ReliableMessageCompensationService(
                producerLogStore,
                distributedExecutionLock,
                dispatcher,
                recordFactory,
                properties.getCompensation().getLockName(),
                properties.getCompensation().getReadyResendDelay(),
                properties.getCompensation().getDeadAfter(),
                properties.getCompensation().getMaxRetryTimes(),
                properties.getCompensation().getBatchSize(),
                properties.getCompensation().getLockWaitTimeout(),
                properties.getCompensation().getLockLeaseTimeout()
        );
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageProducerLifecycle reliableMessageProducerLifecycle(KafkaTemplate<String, String> kafkaTemplate) {
        return new ReliableMessageProducerLifecycle(kafkaTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageConsumerLifecycle reliableMessageConsumerLifecycle(ReliableMessageListenerRegistrar listenerRegistrar,
                                                                            ConsumerRuntimeOrchestrator orchestrator,
                                                                            ReliableMessageProperties properties) {
        return new ReliableMessageConsumerLifecycle(listenerRegistrar, orchestrator, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "quick.reliable-message.compensation", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ReliableMessageCompensationLifecycle reliableMessageCompensationLifecycle(
            ReliableMessageCompensationService compensationService,
            ScheduledExecutorService reliableMessageCompensationScheduler,
            ReliableMessageProperties properties) {
        return new ReliableMessageCompensationLifecycle(compensationService, reliableMessageCompensationScheduler, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageShutdownCoordinator reliableMessageShutdownCoordinator(
            ExecutorService reliableMessageBusinessExecutor,
            ScheduledExecutorService reliableMessageCompensationScheduler) {
        return new ReliableMessageShutdownCoordinator(reliableMessageBusinessExecutor, reliableMessageCompensationScheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageStartupValidator reliableMessageStartupValidator(
            ObjectProvider<MessageTransportSender> transportSenderProvider,
            ObjectProvider<ProducerLogStore> producerLogStoreProvider,
            ObjectProvider<ConsumerStateStore> consumerStateStoreProvider,
            ObjectProvider<DistributedExecutionLock> distributedExecutionLockProvider,
            ReliableMessageProperties properties) {
        return new ReliableMessageStartupValidator(
                transportSenderProvider,
                producerLogStoreProvider,
                consumerStateStoreProvider,
                distributedExecutionLockProvider,
                properties
        );
    }

    /**
     * 启动校验器。
     */
    public static class ReliableMessageStartupValidator implements InitializingBean {

        private final ObjectProvider<MessageTransportSender> transportSenderProvider;
        private final ObjectProvider<ProducerLogStore> producerLogStoreProvider;
        private final ObjectProvider<ConsumerStateStore> consumerStateStoreProvider;
        private final ObjectProvider<DistributedExecutionLock> distributedExecutionLockProvider;
        private final ReliableMessageProperties properties;

        public ReliableMessageStartupValidator(ObjectProvider<MessageTransportSender> transportSenderProvider,
                                              ObjectProvider<ProducerLogStore> producerLogStoreProvider,
                                              ObjectProvider<ConsumerStateStore> consumerStateStoreProvider,
                                              ObjectProvider<DistributedExecutionLock> distributedExecutionLockProvider,
                                              ReliableMessageProperties properties) {
            this.transportSenderProvider = transportSenderProvider;
            this.producerLogStoreProvider = producerLogStoreProvider;
            this.consumerStateStoreProvider = consumerStateStoreProvider;
            this.distributedExecutionLockProvider = distributedExecutionLockProvider;
            this.properties = properties;
        }

        @Override
        public void afterPropertiesSet() {
            if (transportSenderProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到消息传输发送器，请确认是否已接入 Kafka");
            }
            if (producerLogStoreProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到生产日志存储，请确认 MongoDB 配置是否完整");
            }
            if (properties.getCompensation().isEnabled() && distributedExecutionLockProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("补偿任务已启用，但未检测到分布式锁实现，请确认 Redisson 配置是否完整");
            }
        }
    }
}
