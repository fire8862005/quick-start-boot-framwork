package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ExecutorService;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerIdempotencyStore;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;

/**
 * 可靠消息消费侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = { "org.dw.reliablemessage.autoconfigure.ReliableMessageCommonAutoConfiguration",
        "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration",
        "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration",
        "org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration",
        "org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration" })
@Conditional(ReliableMessageConsumerStarterCondition.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReliableMessageConsumerAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageListenerRegistrar reliableMessageListenerRegistrar(ApplicationContext applicationContext,
            ReliableMessageProperties properties, ReliableMessageSubscriptionResolver subscriptionResolver) {
        return new ReliableMessageListenerRegistrar(applicationContext, properties, subscriptionResolver);
    }

    @Bean
    @ConditionalOnClass(
            name = "org.dw.reliablemessage.starter.kafka.consumer.ReliableMessageKafkaConsumerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(
            type = "org.springframework.kafka.core.ConsumerFactory")
    @ConditionalOnMissingBean
    public ReliableMessageSubscriptionResolver kafkaReliableMessageSubscriptionResolver(
            ReliableMessageProperties properties, Environment environment) {
        return new KafkaConfiguredSubscriptionResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(
            name = "org.dw.reliablemessage.starter.pulsar.consumer.ReliableMessagePulsarConsumerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(
            type = "org.springframework.pulsar.core.PulsarConsumerFactory")
    @ConditionalOnMissingBean
    public ReliableMessageSubscriptionResolver pulsarReliableMessageSubscriptionResolver(
            ReliableMessageProperties properties, Environment environment) {
        return new PulsarConfiguredSubscriptionResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(
            name = "org.dw.reliablemessage.starter.rabbitmq.consumer.ReliableMessageRabbitmqConsumerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(
            type = "org.springframework.amqp.rabbit.connection.ConnectionFactory")
    @ConditionalOnMissingBean
    public ReliableMessageSubscriptionResolver rabbitmqReliableMessageSubscriptionResolver(
            ReliableMessageProperties properties, Environment environment) {
        return new RabbitmqConfiguredSubscriptionResolver(properties, environment);
    }

    @Bean
    @ConditionalOnClass(
            name = "org.dw.reliablemessage.starter.rocketmq.consumer.ReliableMessageRocketmqConsumerStarterMarker")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(
            type = "org.apache.rocketmq.spring.autoconfigure.RocketMQProperties")
    @ConditionalOnMissingBean
    public ReliableMessageSubscriptionResolver rocketmqReliableMessageSubscriptionResolver(
            ReliableMessageProperties properties, Environment environment) {
        return new RocketmqConfiguredSubscriptionResolver(properties, environment);
    }

    @Bean("reliableMessageBusinessExecutor")
    @ConditionalOnMissingBean(name = "reliableMessageBusinessExecutor")
    public ReliableMessageBusinessExecutor reliableMessageBusinessExecutor(ReliableMessageProperties properties) {
        return new ReliableMessageBusinessExecutor(properties.getConsumer().getBusinessExecutorThreads(),
                properties.getConsumer().getBusinessExecutorQueueCapacity(), runnable -> {
                    Thread thread = new Thread(runnable, "reliable-message-business");
                    thread.setDaemon(true);
                    return thread;
                });
    }

    @Bean
    @ConditionalOnMissingBean
    public ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator(
            ObjectProvider<MessageTransportConsumerBinder> consumerBinderProvider,
            ObjectProvider<ConsumerClaimStore> consumerClaimStoreProvider,
            ObjectProvider<ConsumerRetryStore> consumerRetryStoreProvider,
            ObjectProvider<ConsumerParkedStore> consumerParkedStoreProvider,
            ObjectProvider<ConsumerBlockStore> consumerBlockStoreProvider,
            ObjectProvider<ConsumerCommitLedger> consumerCommitLedgerProvider,
            ObjectProvider<ConsumerOffsetStore> consumerOffsetStoreProvider,
            ObjectProvider<ConsumerIdempotencyStore> consumerIdempotencyStoreProvider,
            ObjectProvider<ConsumerWorkStore> consumerWorkStoreProvider,
            ObjectProvider<ConsumerRetryHandoff> consumerRetryHandoffProvider,
            ReliableMessageDigestGenerator digestGenerator, ReliableMessageRecordFactory recordFactory,
            @Qualifier("reliableMessageBusinessExecutor") ExecutorService reliableMessageBusinessExecutor,
            ReliableMessageProperties properties,
            ObjectProvider<ReliableMessageObservationCollector> observationCollectorProvider,
            ReliableMessageTraceContextBridge traceContextBridge) {
        return new ConsumerRuntimeOrchestrator(consumerBinderProvider.getIfAvailable(),
                consumerClaimStoreProvider.getIfAvailable(), consumerRetryStoreProvider.getIfAvailable(),
                consumerParkedStoreProvider.getIfAvailable(), consumerBlockStoreProvider.getIfAvailable(),
                consumerCommitLedgerProvider.getIfAvailable(), consumerOffsetStoreProvider.getIfAvailable(),
                consumerIdempotencyStoreProvider.getIfAvailable(), consumerWorkStoreProvider.getIfAvailable(),
                consumerRetryHandoffProvider.getIfAvailable(), digestGenerator, recordFactory,
                reliableMessageBusinessExecutor, properties.getConsumer().getDefaultTimeout(),
                properties.getConsumer().getPollTimeout(), properties.getConsumer().getBatchCommitSize(),
                observationCollectorProvider.getIfAvailable(() -> ReliableMessageObservationCollector.NO_OP),
                traceContextBridge);
    }

    @Bean
    @ConditionalOnBean({ ReliableMessageListenerRegistrar.class, ConsumerRuntimeOrchestrator.class })
    @ConditionalOnMissingBean
    public ReliableMessageConsumerLifecycle reliableMessageConsumerLifecycle(
            ReliableMessageListenerRegistrar listenerRegistrar, ConsumerRuntimeOrchestrator orchestrator,
            ReliableMessageProperties properties) {
        return new ReliableMessageConsumerLifecycle(listenerRegistrar, orchestrator, properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "reliableMessageConsumerStartupValidator")
    public InitializingBean reliableMessageConsumerStartupValidator(
            ObjectProvider<MessageTransportConsumerBinder> consumerBinderProvider,
            ObjectProvider<ConsumerClaimStore> consumerClaimStoreProvider,
            ObjectProvider<ConsumerRetryStore> consumerRetryStoreProvider,
            ObjectProvider<ConsumerParkedStore> consumerParkedStoreProvider,
            ObjectProvider<ConsumerBlockStore> consumerBlockStoreProvider,
            ObjectProvider<ConsumerCommitLedger> consumerCommitLedgerProvider,
            ObjectProvider<ConsumerOffsetStore> consumerOffsetStoreProvider,
            ObjectProvider<ConsumerIdempotencyStore> consumerIdempotencyStoreProvider,
            ObjectProvider<ConsumerWorkStore> consumerWorkStoreProvider,
            ObjectProvider<ConsumerRetryHandoff> consumerRetryHandoffProvider) {
        return () -> {
            if (consumerBinderProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到消费传输绑定器，请确认是否已接入 consumer transport");
            }
            if (consumerClaimStoreProvider.getIfAvailable() == null
                    || consumerRetryStoreProvider.getIfAvailable() == null
                    || consumerParkedStoreProvider.getIfAvailable() == null
                    || consumerBlockStoreProvider.getIfAvailable() == null
                    || consumerCommitLedgerProvider.getIfAvailable() == null
                    || consumerOffsetStoreProvider.getIfAvailable() == null
                    || consumerIdempotencyStoreProvider.getIfAvailable() == null
                    || consumerWorkStoreProvider.getIfAvailable() == null
                    || consumerRetryHandoffProvider.getIfAvailable() == null) {
                throw new ReliableMessageConfigurationException("未检测到消费状态存储，请确认 MongoDB 配置是否完整");
            }
        };
    }

    @Bean
    @ConditionalOnBean(name = "reliableMessageBusinessExecutor")
    @ConditionalOnMissingBean(name = "reliableMessageConsumerShutdownCoordinator")
    public ReliableMessageShutdownCoordinator reliableMessageConsumerShutdownCoordinator(
            @Qualifier("reliableMessageBusinessExecutor") ExecutorService reliableMessageBusinessExecutor) {
        return new ReliableMessageShutdownCoordinator(reliableMessageBusinessExecutor);
    }

}
