package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.gateway.DefaultReliableMessageGateway;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;

/**
 * 可靠消息生产侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.dw.reliablemessage.autoconfigure.ReliableMessageCommonAutoConfiguration",
        "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration",
        "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration",
        "org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration",
        "org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration"
})
@Conditional(ReliableMessageProducerStarterCondition.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReliableMessageProducerAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageDispatcher reliableMessageDispatcher(MessageTransportSender transportSender,
                                                               ProducerLogStore producerLogStore,
                                                               ReliableMessageNormalizer normalizer,
                                                               ReliableMessageDigestGenerator digestGenerator,
                                                               ReliableMessageRecordFactory recordFactory,
                                                               ReliableMessageProperties properties,
                                                               ObjectProvider<ReliableMessageObservationCollector> observationCollectorProvider,
                                                               ReliableMessageTraceContextBridge traceContextBridge) {
        return new ReliableMessageDispatcher(
                transportSender,
                producerLogStore,
                normalizer,
                digestGenerator,
                recordFactory,
                properties.getProducer().getDefaultSyncTimeout(),
                observationCollectorProvider.getIfAvailable(() -> ReliableMessageObservationCollector.NO_OP),
                traceContextBridge
        );
    }

    @Bean
    @ConditionalOnMissingBean(ReliableMessageGateway.class)
    public ReliableMessageGateway reliableMessageGateway(ReliableMessageDispatcher dispatcher,
                                                         ReliableMessagePublisherResolver publisherResolver,
                                                         PublisherBusinessDigestResolver publisherBusinessDigestResolver,
                                                         ReliableMessageProperties properties) {
        return new ConfiguredReliableMessageGateway(
                new DefaultReliableMessageGateway(dispatcher, properties.getProducer().getDefaultSyncTimeout()),
                publisherResolver,
                publisherBusinessDigestResolver
        );
    }

    @Bean
    @ConditionalOnMissingBean
    public PublisherBusinessDigestResolver publisherBusinessDigestResolver(ObjectMapper objectMapper) {
        return new PublisherBusinessDigestResolver(objectMapper);
    }

    @Bean
    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(type = "org.springframework.kafka.core.KafkaTemplate")
    @ConditionalOnMissingBean
    public ReliableMessagePublisherResolver kafkaReliableMessagePublisherResolver(ReliableMessageProperties properties,
                                                                                 Environment environment) {
        return new KafkaConfiguredPublisherResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(type = "org.springframework.pulsar.core.PulsarProducerFactory")
    @ConditionalOnMissingBean
    public ReliableMessagePublisherResolver pulsarReliableMessagePublisherResolver(ReliableMessageProperties properties,
                                                                                   Environment environment) {
        return new PulsarConfiguredPublisherResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(type = "org.springframework.amqp.rabbit.core.RabbitTemplate")
    @ConditionalOnMissingBean
    public ReliableMessagePublisherResolver rabbitmqReliableMessagePublisherResolver(ReliableMessageProperties properties,
                                                                                     Environment environment) {
        return new RabbitmqConfiguredPublisherResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(type = "org.apache.rocketmq.spring.core.RocketMQTemplate")
    @ConditionalOnMissingBean
    public ReliableMessagePublisherResolver rocketmqReliableMessagePublisherResolver(ReliableMessageProperties properties,
                                                                                     Environment environment) {
        return new RocketmqConfiguredPublisherResolver(properties, environment);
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
    @ConditionalOnProperty(prefix = "quick.reliable-message.compensation", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ReliableMessageCompensationService reliableMessageCompensationService(ProducerLogStore producerLogStore,
                                                                                 DistributedExecutionLock distributedExecutionLock,
                                                                                 ReliableMessageDispatcher dispatcher,
                                                                                 ReliableMessageRecordFactory recordFactory,
                                                                                 ReliableMessageProperties properties,
                                                                                 ObjectProvider<ReliableMessageObservationCollector> observationCollectorProvider,
                                                                                 ReliableMessageTraceContextBridge traceContextBridge) {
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
                properties.getCompensation().getLockLeaseTimeout(),
                observationCollectorProvider.getIfAvailable(() -> ReliableMessageObservationCollector.NO_OP),
                traceContextBridge
        );
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "quick.reliable-message.compensation", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ReliableMessageCompensationLifecycle reliableMessageCompensationLifecycle(
            ReliableMessageCompensationService compensationService,
            @Qualifier("reliableMessageCompensationScheduler") ScheduledExecutorService reliableMessageCompensationScheduler,
            ReliableMessageProperties properties) {
        return new ReliableMessageCompensationLifecycle(compensationService, reliableMessageCompensationScheduler, properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "reliableMessageProducerStartupValidator")
    public InitializingBean reliableMessageProducerStartupValidator(
            ObjectProvider<MessageTransportSender> transportSenderProvider,
            ObjectProvider<ProducerLogStore> producerLogStoreProvider,
            ObjectProvider<DistributedExecutionLock> distributedExecutionLockProvider,
            ReliableMessageProperties properties) {
        return () -> {
            if (transportSenderProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到消息传输发送器，请确认是否已接入 producer transport");
            }
            if (producerLogStoreProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到生产日志存储，请确认 MongoDB 配置是否完整");
            }
            if (properties.getCompensation().isEnabled() && distributedExecutionLockProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("补偿任务已启用，但未检测到分布式锁实现，请确认 Redisson 配置是否完整");
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "reliableMessageProducerShutdownCoordinator")
    public ReliableMessageShutdownCoordinator reliableMessageProducerShutdownCoordinator(
            @Qualifier("reliableMessageCompensationScheduler") ScheduledExecutorService reliableMessageCompensationScheduler) {
        return new ReliableMessageShutdownCoordinator(reliableMessageCompensationScheduler);
    }
}
