package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.gateway.ReliableMessageSendMetadataHolder;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.kafka.api.KafkaReliableMessageOperations;
import org.dw.reliablemessage.kafka.api.nativeaccess.KafkaNativeAccess;
import org.dw.reliablemessage.pulsar.api.PulsarReliableMessageOperations;
import org.dw.reliablemessage.pulsar.api.nativeaccess.PulsarNativeAccess;
import org.dw.reliablemessage.pulsar.api.spec.PulsarSubscriptionType;
import org.dw.reliablemessage.rabbitmq.api.RabbitmqReliableMessageOperations;
import org.dw.reliablemessage.rabbitmq.api.nativeaccess.RabbitmqNativeAccess;
import org.dw.reliablemessage.rocketmq.api.RocketmqReliableMessageOperations;
import org.dw.reliablemessage.rocketmq.api.nativeaccess.RocketmqNativeAccess;
import org.dw.reliablemessage.lock.redisson.config.RedissonReliableMessageLockAutoConfiguration;
import org.dw.reliablemessage.store.mongodb.MongoConsumerStateStore;
import org.dw.reliablemessage.store.mongodb.RecoverableConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.TransactionalConsumerParkedReplayCompletionStrategy;
import org.dw.reliablemessage.store.mongodb.config.MongoReliableMessageStoreAutoConfiguration;
import org.dw.reliablemessage.transport.kafka.config.KafkaReliableMessageConsumerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.kafka.config.KafkaReliableMessageNativeAccessAutoConfiguration;
import org.dw.reliablemessage.transport.kafka.config.KafkaReliableMessageProducerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.pulsar.config.PulsarReliableMessageConsumerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.pulsar.config.PulsarReliableMessageNativeAccessAutoConfiguration;
import org.dw.reliablemessage.transport.pulsar.config.PulsarReliableMessageProducerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.rabbitmq.config.RabbitmqReliableMessageConsumerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.rabbitmq.config.RabbitmqReliableMessageNativeAccessAutoConfiguration;
import org.dw.reliablemessage.transport.rabbitmq.config.RabbitmqReliableMessageProducerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.rocketmq.config.RocketmqReliableMessageConsumerTransportAutoConfiguration;
import org.dw.reliablemessage.transport.rocketmq.config.RocketmqReliableMessageNativeAccessAutoConfiguration;
import org.dw.reliablemessage.transport.rocketmq.config.RocketmqReliableMessageProducerTransportAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.apache.pulsar.client.api.PulsarClient;
import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.pulsar.core.PulsarConsumerFactory;
import org.springframework.pulsar.core.PulsarProducerFactory;
import org.springframework.pulsar.core.PulsarTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import quick.start.boot.json.api.support.JsonObjectMapperFactory;
import quick.start.boot.json.autoconfigure.JsonAutoConfiguration;

/**
 * 自动装配测试。
 */
class ReliableMessageAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    JacksonAutoConfiguration.class,
                    JsonAutoConfiguration.class,
                    ReliableMessageCommonAutoConfiguration.class,
                    ReliableMessageProducerAutoConfiguration.class,
                    ReliableMessageConsumerAutoConfiguration.class,
                    KafkaReliableMessageProducerTransportAutoConfiguration.class,
                    KafkaReliableMessageNativeAccessAutoConfiguration.class,
                    KafkaReliableMessageConsumerTransportAutoConfiguration.class,
                    PulsarReliableMessageProducerTransportAutoConfiguration.class,
                    PulsarReliableMessageNativeAccessAutoConfiguration.class,
                    PulsarReliableMessageConsumerTransportAutoConfiguration.class,
                    RabbitmqReliableMessageProducerTransportAutoConfiguration.class,
                    RabbitmqReliableMessageNativeAccessAutoConfiguration.class,
                    RabbitmqReliableMessageConsumerTransportAutoConfiguration.class,
                    RocketmqReliableMessageProducerTransportAutoConfiguration.class,
                    RocketmqReliableMessageNativeAccessAutoConfiguration.class,
                    RocketmqReliableMessageConsumerTransportAutoConfiguration.class,
                    MongoReliableMessageStoreAutoConfiguration.class,
                    RedissonReliableMessageLockAutoConfiguration.class))
            .withPropertyValues(
                    "quick.reliable-message.enabled=true",
                    "quick.reliable-message.consumer.auto-startup=false",
                    "quick.reliable-message.compensation.enabled=false"
            );

    @Test
    void shouldLoadStarterBeansAndRegisterListeners() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MixedModeConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.orderPaid.topic=demo-annotated-topic",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.group=demo-annotated-group"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(KafkaReliableMessageOperations.class);
                    assertThat(context).hasSingleBean(KafkaNativeAccess.class);
                    assertThat(context).hasSingleBean(ReliableMessageListenerRegistrar.class);
                    assertThat(context).hasSingleBean(ConsumerRuntimeOrchestrator.class);

                    ListenerRegistry listenerRegistry = context.getBean(ReliableMessageListenerRegistrar.class).getListenerRegistry();
                    assertThat(listenerRegistry.size()).isEqualTo(2);
                    assertThat(listenerRegistry.getBySubscription("demo-annotated-topic", "demo-annotated-group")).isNotNull();
                    assertThat(listenerRegistry.getBySubscription("demo-handler-topic", "demo-handler-group")).isNotNull();
                    KafkaNativeAccess nativeAccess = context.getBean(KafkaNativeAccess.class);
                    assertThat(nativeAccess.kafkaTemplate()).isPresent();
                    assertThat(nativeAccess.producerFactory()).isPresent();
                    assertThat(nativeAccess.consumerFactory()).isPresent();
                });
    }

    @Test
    void shouldLoadRabbitmqStarterBeansAndRegisterListeners() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(RabbitmqInfrastructureConfiguration.class, RabbitmqListenerConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.subscriptions.orderPaid.concurrency=2",
                        "quick.reliable-message.subscriptions.orderPaid.timeout=12s",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.exchange=demo.exchange",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.routing-key=order.paid",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.queue=order.paid.queue",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.binding-key=order.*",
                        "quick.reliable-message.rabbitmq.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.publishers.orderPaid.type=ORDER_PAID",
                        "quick.reliable-message.rabbitmq.publishers.orderPaid.binding=orderPaid"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(RabbitmqReliableMessageOperations.class);
                    assertThat(context).hasSingleBean(RabbitmqNativeAccess.class);
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .listeners()
                            .get(0)
                            .definition();
                    assertThat(definition.getTopic()).startsWith("rabbitmq://");
                    assertThat(definition.getGroup()).isEqualTo("order.paid.queue");
                    assertThat(definition.getConcurrency()).isEqualTo(2);
                });
    }

    @Test
    void shouldCreateMongoStoreBeansForRabbitmqStarter() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(RabbitmqInfrastructureConfiguration.class, RabbitmqListenerConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.exchange=order.exchange",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.routing-key=order.paid",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.queue=order.paid.queue",
                        "quick.reliable-message.rabbitmq.bindings.orderPaid.binding-key=order.*",
                        "quick.reliable-message.rabbitmq.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.publishers.orderPaid.type=ORDER_PAID",
                        "quick.reliable-message.rabbitmq.publishers.orderPaid.binding=orderPaid"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ProducerLogStore.class);
                    assertThat(context).hasSingleBean(ConsumerStateStore.class);
                });
    }

    @Test
    void shouldUseRecoverableParkedReplayCompletionStrategyByDefault() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class)
                .run(context -> {
                    ConsumerStateStore consumerStateStore = context.getBean(ConsumerStateStore.class);

                    assertThat(consumerStateStore).isInstanceOf(MongoConsumerStateStore.class);
                    Object strategy = ReflectionTestUtils.getField(consumerStateStore, "parkedReplayCompletionStrategy");
                    assertThat(strategy).isInstanceOf(RecoverableConsumerParkedReplayCompletionStrategy.class);
                });
    }

    @Test
    void shouldUseTransactionalParkedReplayCompletionStrategyWhenConfigured() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.store.mongodb.parked-replay-completion-strategy=transactional")
                .run(context -> {
                    ConsumerStateStore consumerStateStore = context.getBean(ConsumerStateStore.class);

                    assertThat(consumerStateStore).isInstanceOf(MongoConsumerStateStore.class);
                    Object strategy = ReflectionTestUtils.getField(consumerStateStore, "parkedReplayCompletionStrategy");
                    assertThat(strategy).isInstanceOf(TransactionalConsumerParkedReplayCompletionStrategy.class);
                });
    }

    @Test
    void shouldLoadRocketmqStarterBeansAndRegisterListeners() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar",
                        "org.dw.reliablemessage.starter.rabbitmq"))
                .withUserConfiguration(RocketmqInfrastructureConfiguration.class, RocketmqListenerConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.subscriptions.orderPaid.concurrency=2",
                        "quick.reliable-message.subscriptions.orderPaid.timeout=15s",
                        "quick.reliable-message.rocketmq.bindings.orderPaid.topic=demo-topic",
                        "quick.reliable-message.rocketmq.bindings.orderPaid.tag=order-paid",
                        "quick.reliable-message.rocketmq.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.rocketmq.subscriptions.orderPaid.consumer-group=order-paid-group",
                        "quick.reliable-message.publishers.orderPaid.type=ORDER_PAID",
                        "quick.reliable-message.rocketmq.publishers.orderPaid.binding=orderPaid"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(RocketmqReliableMessageOperations.class);
                    assertThat(context).hasSingleBean(RocketmqNativeAccess.class);
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .listeners()
                            .get(0)
                            .definition();
                    assertThat(definition.getTopic()).startsWith("rocketmq://");
                    assertThat(definition.getGroup()).isEqualTo("order-paid-group");
                    assertThat(definition.getConcurrency()).isEqualTo(2);
                });
    }

    @Test
    void shouldCreateMongoStoreBeansForRocketmqStarter() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar",
                        "org.dw.reliablemessage.starter.rabbitmq"))
                .withUserConfiguration(RocketmqInfrastructureConfiguration.class, RocketmqListenerConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.rocketmq.bindings.orderPaid.topic=demo-topic",
                        "quick.reliable-message.rocketmq.bindings.orderPaid.tag=order-paid",
                        "quick.reliable-message.rocketmq.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.rocketmq.subscriptions.orderPaid.consumer-group=order-paid-group",
                        "quick.reliable-message.publishers.orderPaid.type=ORDER_PAID",
                        "quick.reliable-message.rocketmq.publishers.orderPaid.binding=orderPaid"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ProducerLogStore.class);
                    assertThat(context).hasSingleBean(ConsumerStateStore.class);
                });
    }

    @Test
    void shouldFailWhenMongoTemplateMissing() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka.consumer",
                        "org.dw.reliablemessage.starter.pulsar.consumer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(KafkaOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("ProducerLogStore");
                });
    }

    @Test
    void shouldFailWhenDuplicateResolvedTopicGroupDefined() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, DuplicateSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.subscriptions.first.topic=duplicate-topic",
                        "quick.reliable-message.kafka.subscriptions.first.group=duplicate-group",
                        "quick.reliable-message.kafka.subscriptions.second.topic=duplicate-topic",
                        "quick.reliable-message.kafka.subscriptions.second.group=duplicate-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("重复的 topic/group");
                });
    }

    @Test
    void shouldResolveAnnotatedSubscriptionAndDefaults() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.consumer.default-concurrency=3",
                        "quick.reliable-message.consumer.default-timeout=35s",
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("payment-topic", "payment-group")
                            .definition();
                    assertThat(definition.getConcurrency()).isEqualTo(3);
                    assertThat(definition.getTimeout()).isEqualTo(Duration.ofSeconds(35));
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.BLOCK);
                    assertThat(definition.getRetryOptions().maxAttempts()).isEqualTo(3);
                    assertThat(definition.getRetryOptions().initialBackoff()).isEqualTo(Duration.ofSeconds(1));
                    assertThat(definition.getRetryOptions().multiplier()).isEqualTo(2.0d);
                    assertThat(definition.getRetryOptions().maxBackoff()).isEqualTo(Duration.ofSeconds(30));
                    assertThat(definition.isRetryConfigured()).isFalse();
                });
    }

    @Test
    void shouldResolveAnnotatedRetryPolicyAndOptionsFromLogicalSubscription() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group",
                        "quick.reliable-message.subscriptions.payment.failure-policy=RETRY_THEN_PARK",
                        "quick.reliable-message.subscriptions.payment.retry.max-attempts=5",
                        "quick.reliable-message.subscriptions.payment.retry.initial-backoff=2s",
                        "quick.reliable-message.subscriptions.payment.retry.multiplier=1.5",
                        "quick.reliable-message.subscriptions.payment.retry.max-backoff=20s"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("payment-topic", "payment-group")
                            .definition();
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.RETRY_THEN_PARK);
                    assertThat(definition.getRetryOptions().maxAttempts()).isEqualTo(5);
                    assertThat(definition.getRetryOptions().initialBackoff()).isEqualTo(Duration.ofSeconds(2));
                    assertThat(definition.getRetryOptions().multiplier()).isEqualTo(1.5d);
                    assertThat(definition.getRetryOptions().maxBackoff()).isEqualTo(Duration.ofSeconds(20));
                    assertThat(definition.isRetryConfigured()).isTrue();
                });
    }

    @Test
    void shouldRejectInvalidSubscriptionRetryOptions() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group",
                        "quick.reliable-message.subscriptions.payment.failure-policy=RETRY_THEN_BLOCK",
                        "quick.reliable-message.subscriptions.payment.retry.max-attempts=0"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.subscriptions.<name>.retry.max-attempts")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldResolveAnnotatedFailurePolicyFromLogicalSubscription() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group",
                        "quick.reliable-message.subscriptions.payment.failure-policy=PARK_AND_ADVANCE"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("payment-topic", "payment-group")
                            .definition();
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.PARK_AND_ADVANCE);
                });
    }

    @Test
    void shouldResolveAnnotatedMessageOnlySignatureByGenericPayloadType() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MessageOnlyAnnotatedConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.messageOnly.topic=message-only-topic",
                        "quick.reliable-message.kafka.subscriptions.messageOnly.binding=messageOnly",
                        "quick.reliable-message.kafka.subscriptions.messageOnly.group=message-only-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("message-only-topic", "message-only-group")
                            .definition();
                    assertThat(definition.getPayloadType()).isEqualTo(AnnotatedPayload.class);
                });
    }

    @Test
    void shouldAllowAnnotatedMessageOnlySignatureWithExplicitPayloadTypeFallback() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MessageOnlyFallbackConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.messageFallback.topic=message-fallback-topic",
                        "quick.reliable-message.kafka.subscriptions.messageFallback.binding=messageFallback",
                        "quick.reliable-message.kafka.subscriptions.messageFallback.group=message-fallback-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("message-fallback-topic", "message-fallback-group")
                            .definition();
                    assertThat(definition.getPayloadType()).isEqualTo(AnnotatedPayload.class);
                });
    }

    @Test
    void shouldFailWhenAnnotatedMessageOnlySignatureUsesWildcardWithoutPayloadType() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MessageOnlyMissingPayloadTypeConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.messageWildcard.topic=message-wildcard-topic",
                        "quick.reliable-message.kafka.subscriptions.messageWildcard.binding=messageWildcard",
                        "quick.reliable-message.kafka.subscriptions.messageWildcard.group=message-wildcard-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("payloadType");
                    assertThat(context.getStartupFailure()).hasMessageContaining("ReliableMessage<T>");
                });
    }

    @Test
    void shouldSupportComposedSubscriptionAnnotation() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, ComposedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.orderPaid.topic=composed-topic",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.group=composed-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("composed-topic", "composed-group")
                            .definition();
                    assertThat(definition.getPayloadType()).isEqualTo(AnnotatedPayload.class);
                });
    }

    @Test
    void shouldFailWhenAnnotatedSubscriptionMissing() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MissingSubscriptionConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("未找到逻辑订阅配置");
                });
    }

    @Test
    void shouldKeepExplicitHandlerDefinitionAsPrimaryPath() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, ExplicitHandlerDefinitionConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("explicit-handler-topic", "explicit-handler-group")
                            .definition();
                    assertThat(definition.getBeanName()).isEqualTo("explicitHandler");
                    assertThat(definition.getConcurrency()).isEqualTo(2);
                    assertThat(definition.getTimeout()).isEqualTo(Duration.ofSeconds(12));
                });
    }

    @Test
    void shouldAllowHandlerDefinitionSubscriptionSugarForMissingFieldsOnly() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, HandlerDefinitionSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.consumer.default-concurrency=4",
                        "quick.reliable-message.consumer.default-timeout=30s",
                        "quick.reliable-message.kafka.bindings.inventory.topic=inventory-topic",
                        "quick.reliable-message.kafka.subscriptions.inventory.binding=inventory",
                        "quick.reliable-message.kafka.subscriptions.inventory.group=inventory-group",
                        "quick.reliable-message.kafka.subscriptions.inventory.timeout=18s"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("inventory-topic", "inventory-group")
                            .definition();
                    assertThat(definition.getConcurrency()).isEqualTo(1);
                    assertThat(definition.getTimeout()).isEqualTo(Duration.ofSeconds(18));
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.BLOCK);
                });
    }

    @Test
    void shouldResolveHandlerFailurePolicyFromLogicalSubscriptionWhenDefinitionDoesNotSetIt() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, HandlerDefinitionSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.inventory.topic=inventory-topic",
                        "quick.reliable-message.kafka.subscriptions.inventory.binding=inventory",
                        "quick.reliable-message.kafka.subscriptions.inventory.group=inventory-group",
                        "quick.reliable-message.subscriptions.inventory.failure-policy=PARK_AND_ADVANCE"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("inventory-topic", "inventory-group")
                            .definition();
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.PARK_AND_ADVANCE);
                });
    }

    @Test
    void shouldPreferExplicitHandlerFailurePolicyOverLogicalSubscription() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, HandlerFailurePolicyOverrideConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.inventory.topic=inventory-topic",
                        "quick.reliable-message.kafka.subscriptions.inventory.binding=inventory",
                        "quick.reliable-message.kafka.subscriptions.inventory.group=inventory-group",
                        "quick.reliable-message.subscriptions.inventory.failure-policy=PARK_AND_ADVANCE"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("inventory-topic", "inventory-group")
                            .definition();
                    assertThat(definition.getFailurePolicy()).isEqualTo(ConsumerFailurePolicy.BLOCK);
                });
    }

    @Test
    void shouldLazyResolveListenerBeansUntilFirstInvocation() throws Exception {
        LazyListenerConfiguration.annotatedInstantiationCount.set(0);
        LazyListenerConfiguration.handlerInstantiationCount.set(0);
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, LazyListenerConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.lazyAnnotated.topic=lazy-annotated-topic",
                        "quick.reliable-message.kafka.subscriptions.lazyAnnotated.binding=lazyAnnotated",
                        "quick.reliable-message.kafka.subscriptions.lazyAnnotated.group=lazy-annotated-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ListenerRegistry listenerRegistry = context.getBean(ReliableMessageListenerRegistrar.class).getListenerRegistry();

                    assertThat(LazyListenerConfiguration.annotatedInstantiationCount.get()).isZero();
                    assertThat(LazyListenerConfiguration.handlerInstantiationCount.get()).isZero();

                    listenerRegistry.getBySubscription("lazy-annotated-topic", "lazy-annotated-group")
                            .invoker()
                            .invoke(ReliableMessage.of("lazy-annotated-topic", "TYPE", "DEFAULT", "ORD-L-1",
                                    new LazyListenerConfiguration.LazyPayload("ORD-L-1")));
                    listenerRegistry.getBySubscription("lazy-handler-topic", "lazy-handler-group")
                            .invoker()
                            .invoke(ReliableMessage.of("lazy-handler-topic", "TYPE", "DEFAULT", "ORD-L-2",
                                    new LazyListenerConfiguration.LazyPayload("ORD-L-2")));

                    assertThat(LazyListenerConfiguration.annotatedInstantiationCount.get()).isEqualTo(1);
                    assertThat(LazyListenerConfiguration.handlerInstantiationCount.get()).isEqualTo(1);
                });
    }

    @Test
    void shouldFailWhenHandlerGenericTypeMismatchesDefinitionPayloadType() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, HandlerPayloadMismatchConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("处理器泛型不匹配");
                });
    }

    @Test
    void shouldBindBatchCommitSizeIntoConsumerRuntimeOrchestrator() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, MixedModeConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.consumer.batch-commit-size=7",
                        "quick.reliable-message.kafka.bindings.orderPaid.topic=demo-annotated-topic",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.group=demo-annotated-group"
                )
                .run(context -> {
                    ConsumerRuntimeOrchestrator orchestrator = context.getBean(ConsumerRuntimeOrchestrator.class);
                    assertThat(ReflectionTestUtils.getField(orchestrator, "batchCommitSize")).isEqualTo(7);
                });
    }

    @Test
    void shouldFailWhenDefaultConcurrencyIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.consumer.default-concurrency=0")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.consumer.default-concurrency")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenBusinessExecutorThreadsIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.consumer.business-executor-threads=0")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.consumer.business-executor-threads")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenBusinessExecutorQueueCapacityIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.consumer.business-executor-queue-capacity=0")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.consumer.business-executor-queue-capacity")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationBatchSizeIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.batch-size=0")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.batch-size")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenSourceSystemIsBlank() {
        contextRunner.withPropertyValues("quick.reliable-message.source-system=")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.source-system")
                            .contains("不能为空");
                });
    }

    @Test
    void shouldFailWhenDefaultSubtypeIsBlank() {
        contextRunner.withPropertyValues("quick.reliable-message.producer.default-subtype=")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.producer.default-subtype")
                            .contains("不能为空");
                });
    }

    @Test
    void shouldFailWhenDefaultSyncTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.producer.default-sync-timeout=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.producer.default-sync-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenDefaultTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.consumer.default-timeout=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.consumer.default-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenPollTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.consumer.poll-timeout=0ms")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.consumer.poll-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenReplayLockTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.ops.replay-lock-timeout=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.ops.replay-lock-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationScanIntervalIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.scan-interval=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.scan-interval")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationReadyResendDelayIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.ready-resend-delay=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.ready-resend-delay")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationDeadAfterIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.dead-after=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.dead-after")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationLockNameIsBlank() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.lock-name=")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.lock-name")
                            .contains("不能为空");
                });
    }

    @Test
    void shouldFailWhenCompensationLockWaitTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.lock-wait-timeout=0ms")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.lock-wait-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldFailWhenCompensationLockLeaseTimeoutIsNotPositive() {
        contextRunner.withPropertyValues("quick.reliable-message.compensation.lock-lease-timeout=0s")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("quick.reliable-message.compensation.lock-lease-timeout")
                            .contains("必须大于 0");
                });
    }

    @Test
    void shouldNotRequireDistributedLockWhenCompensationDisabled() {
        contextRunner.withUserConfiguration(KafkaAndMongoOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).doesNotHaveBean(ReliableMessageCompensationService.class);
                    assertThat(context).doesNotHaveBean(ReliableMessageCompensationLifecycle.class);
                });
    }

    @Test
    void shouldAllowProducerOnlyModeWithoutConsumerInfrastructure() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka.consumer",
                        "org.dw.reliablemessage.starter.pulsar.consumer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(KafkaTemplateAndMongoOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(KafkaReliableMessageOperations.class);
                    assertThat(context).hasSingleBean(KafkaNativeAccess.class);
                    assertThat(context).doesNotHaveBean(ConsumerRuntimeOrchestrator.class);
                    assertThat(context).doesNotHaveBean(ReliableMessageListenerRegistrar.class);
                    KafkaNativeAccess nativeAccess = context.getBean(KafkaNativeAccess.class);
                    assertThat(nativeAccess.kafkaTemplate()).isPresent();
                    assertThat(nativeAccess.producerFactory()).isPresent();
                    assertThat(nativeAccess.consumerFactory()).isEmpty();
                });
    }

    @Test
    void shouldAllowConsumerOnlyModeWithoutProducerInfrastructure() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka.producer",
                        "org.dw.reliablemessage.starter.pulsar.producer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(ConsumerOnlyInfrastructureConfiguration.class, ConsumerOnlyConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.consumerOnly.topic=consumer-only-topic",
                        "quick.reliable-message.kafka.subscriptions.consumerOnly.binding=consumerOnly",
                        "quick.reliable-message.kafka.subscriptions.consumerOnly.group=consumer-only-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).doesNotHaveBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(KafkaNativeAccess.class);
                    assertThat(context).hasSingleBean(ConsumerRuntimeOrchestrator.class);
                    assertThat(context).hasSingleBean(ReliableMessageListenerRegistrar.class);
                    KafkaNativeAccess nativeAccess = context.getBean(KafkaNativeAccess.class);
                    assertThat(nativeAccess.kafkaTemplate()).isEmpty();
                    assertThat(nativeAccess.producerFactory()).isEmpty();
                    assertThat(nativeAccess.consumerFactory()).isPresent();
                });
    }

    @Test
    void shouldLoadPulsarProducerStarterBeans() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar.consumer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(PulsarProducerInfrastructureConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.publishers.orderPaid.type=ORDER_PAID",
                        "quick.reliable-message.pulsar.bindings.orderPaid.tenant=public",
                        "quick.reliable-message.pulsar.bindings.orderPaid.namespace=reliable-message",
                        "quick.reliable-message.pulsar.bindings.orderPaid.topic=demo-order-paid",
                        "quick.reliable-message.pulsar.publishers.orderPaid.binding=orderPaid"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(PulsarReliableMessageOperations.class);
                    assertThat(context).hasSingleBean(PulsarNativeAccess.class);
                    PulsarNativeAccess nativeAccess = context.getBean(PulsarNativeAccess.class);
                    assertThat(nativeAccess.pulsarClient()).isPresent();
                    assertThat(nativeAccess.producerFactory()).isPresent();
                });
    }

    @Test
    void shouldLoadPulsarConsumerStarterBeansAndResolveSubscription() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar.producer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(PulsarConsumerInfrastructureConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.subscriptions.payment.concurrency=2",
                        "quick.reliable-message.subscriptions.payment.timeout=20s",
                        "quick.reliable-message.pulsar.bindings.payment.tenant=public",
                        "quick.reliable-message.pulsar.bindings.payment.namespace=reliable-message",
                        "quick.reliable-message.pulsar.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.pulsar.subscriptions.payment.binding=payment",
                        "quick.reliable-message.pulsar.subscriptions.payment.subscription-name=payment-sub",
                        "quick.reliable-message.pulsar.subscriptions.payment.subscription-type=SHARED"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(ConsumerRuntimeOrchestrator.class);
                    assertThat(context).hasSingleBean(PulsarNativeAccess.class);
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("persistent://public/reliable-message/payment-topic", "payment-sub")
                            .definition();
                    assertThat(definition.getSubscriptionType()).isEqualTo("SHARED");
                    assertThat(definition.getConcurrency()).isEqualTo(2);
                    assertThat(definition.getTimeout()).isEqualTo(Duration.ofSeconds(20));
                });
    }

    @Test
    void shouldBindPulsarSubscriptionTypeAsEnum() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar.producer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(PulsarConsumerInfrastructureConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.pulsar.subscriptions.payment.subscription-type=KEY_SHARED"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ReliableMessageProperties properties = context.getBean(ReliableMessageProperties.class);
                    assertThat(properties.getPulsar().getSubscriptions().get("payment").getSubscriptionType())
                            .isEqualTo(PulsarSubscriptionType.KEY_SHARED);
                });
    }

    @Test
    void shouldFailFastWhenPulsarSubscriptionTypeIsInvalid() {
        contextRunner.withClassLoader(new FilteredClassLoader(
                        "org.dw.reliablemessage.starter.kafka",
                        "org.dw.reliablemessage.starter.pulsar.producer",
                        "org.dw.reliablemessage.starter.rabbitmq",
                        "org.dw.reliablemessage.starter.rocketmq"))
                .withUserConfiguration(PulsarConsumerInfrastructureConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.pulsar.subscriptions.payment.subscription-type=NOT_A_TYPE"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("Could not bind properties");
                    assertThat(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage())
                            .contains("NOT_A_TYPE");
                });
    }

    @Test
    void shouldBuildMessageFromNamedPublisherAndDelegateToExpertGateway() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getProducer().setDefaultSourceSystem("publisher-default-source");
        properties.getProducer().setDefaultSubtype("DEFAULT-SUBTYPE");
        properties.getProducer().setDefaultSyncTimeout(Duration.ofSeconds(9));
        ReliableMessageProperties.Publisher publisher = new ReliableMessageProperties.Publisher();
        publisher.setType("ORDER_PAID");
        publisher.setReadyResendDelay(Duration.ofSeconds(30));
        publisher.setDeadAfter(Duration.ofMinutes(2));
        publisher.setMaxRetryTimes(7);
        properties.getPublishers().put("orderPaid", publisher);
        ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = new ReliableMessageProperties.Kafka.KafkaBinding();
        kafkaBinding.setTopic("publisher-order-topic");
        properties.getKafka().getBindings().put("orderPaid", kafkaBinding);
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = new ReliableMessageProperties.Kafka.KafkaPublisher();
        kafkaPublisher.setBinding("orderPaid");
        properties.getKafka().getPublishers().put("orderPaid", kafkaPublisher);

        ReliableMessageGateway delegate = mock(ReliableMessageGateway.class);
        when(delegate.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(
                delegate,
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment()),
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper())
        );

        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ReliableMessage<HandlerPayload>> messageCaptor = ArgumentCaptor.forClass(ReliableMessage.class);
        ArgumentCaptor<Duration> timeoutCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(delegate).sendSync(messageCaptor.capture(), timeoutCaptor.capture());
        assertThat(messageCaptor.getValue().getTopic()).isEqualTo("publisher-order-topic");
        assertThat(messageCaptor.getValue().getType()).isEqualTo("ORDER_PAID");
        assertThat(messageCaptor.getValue().getSubtype()).isEqualTo("DEFAULT-SUBTYPE");
        assertThat(messageCaptor.getValue().getHeader().sourceSystem()).isEqualTo("publisher-default-source");
        assertThat(messageCaptor.getValue().getBusinessDigest()).isNotBlank();
        assertThat(timeoutCaptor.getValue()).isEqualTo(Duration.ofSeconds(9));
        assertThat(ReliableMessageSendMetadataHolder.get()).isNull();
        ResolvedPublisherDefinition resolvedPublisher = new KafkaConfiguredPublisherResolver(
                properties,
                new org.springframework.core.env.StandardEnvironment()
        ).resolveRequired("orderPaid");
        assertThat(resolvedPublisher.readyResendDelay()).isEqualTo(Duration.ofSeconds(30));
        assertThat(resolvedPublisher.deadAfter()).isEqualTo(Duration.ofMinutes(2));
        assertThat(resolvedPublisher.maxRetryTimes()).isEqualTo(7);
    }

    @Test
    void shouldKeepBusinessDigestStableAcrossNamedPublisherRetries() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getProducer().setDefaultSourceSystem("publisher-default-source");
        ReliableMessageProperties.Publisher publisher = new ReliableMessageProperties.Publisher();
        publisher.setType("ORDER_PAID");
        properties.getPublishers().put("orderPaid", publisher);
        ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = new ReliableMessageProperties.Kafka.KafkaBinding();
        kafkaBinding.setTopic("publisher-order-topic");
        properties.getKafka().getBindings().put("orderPaid", kafkaBinding);
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = new ReliableMessageProperties.Kafka.KafkaPublisher();
        kafkaPublisher.setBinding("orderPaid");
        properties.getKafka().getPublishers().put("orderPaid", kafkaPublisher);

        ReliableMessageGateway delegate = mock(ReliableMessageGateway.class);
        when(delegate.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(
                delegate,
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment()),
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper())
        );

        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo"));
        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ReliableMessage<HandlerPayload>> messageCaptor = ArgumentCaptor.forClass(ReliableMessage.class);
        verify(delegate, times(2)).sendSync(messageCaptor.capture(), any(Duration.class));
        assertThat(messageCaptor.getAllValues().get(0).getBusinessDigest())
                .isEqualTo(messageCaptor.getAllValues().get(1).getBusinessDigest());
    }

    @Test
    void shouldDifferentiateDefaultBusinessDigestWhenPayloadChanges() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getProducer().setDefaultSourceSystem("publisher-default-source");
        ReliableMessageProperties.Publisher publisher = new ReliableMessageProperties.Publisher();
        publisher.setType("ORDER_PAID");
        properties.getPublishers().put("orderPaid", publisher);
        ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = new ReliableMessageProperties.Kafka.KafkaBinding();
        kafkaBinding.setTopic("publisher-order-topic");
        properties.getKafka().getBindings().put("orderPaid", kafkaBinding);
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = new ReliableMessageProperties.Kafka.KafkaPublisher();
        kafkaPublisher.setBinding("orderPaid");
        properties.getKafka().getPublishers().put("orderPaid", kafkaPublisher);

        ReliableMessageGateway delegate = mock(ReliableMessageGateway.class);
        when(delegate.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(
                delegate,
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment()),
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper())
        );

        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo-a"));
        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo-b"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ReliableMessage<HandlerPayload>> messageCaptor = ArgumentCaptor.forClass(ReliableMessage.class);
        verify(delegate, times(2)).sendSync(messageCaptor.capture(), any(Duration.class));
        assertThat(messageCaptor.getAllValues().get(0).getBusinessDigest())
                .isNotEqualTo(messageCaptor.getAllValues().get(1).getBusinessDigest());
    }

    @Test
    void shouldRenderBusinessDigestTemplateFromPayload() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getProducer().setDefaultSourceSystem("publisher-default-source");
        ReliableMessageProperties.Publisher publisher = new ReliableMessageProperties.Publisher();
        publisher.setType("ORDER_PAID");
        publisher.setBusinessDigestTemplate("orderNo={messageKey}|content={payload.content}");
        properties.getPublishers().put("orderPaid", publisher);
        ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = new ReliableMessageProperties.Kafka.KafkaBinding();
        kafkaBinding.setTopic("publisher-order-topic");
        properties.getKafka().getBindings().put("orderPaid", kafkaBinding);
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = new ReliableMessageProperties.Kafka.KafkaPublisher();
        kafkaPublisher.setBinding("orderPaid");
        properties.getKafka().getPublishers().put("orderPaid", kafkaPublisher);

        ReliableMessageGateway delegate = mock(ReliableMessageGateway.class);
        when(delegate.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        PublisherBusinessDigestResolver digestResolver = new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper());
        KafkaConfiguredPublisherResolver publisherResolver =
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment());
        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(delegate, publisherResolver, digestResolver);

        gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ReliableMessage<HandlerPayload>> messageCaptor = ArgumentCaptor.forClass(ReliableMessage.class);
        verify(delegate).sendSync(messageCaptor.capture(), any(Duration.class));
        ResolvedPublisherDefinition resolvedPublisher = publisherResolver.resolveRequired("orderPaid");
        assertThat(messageCaptor.getValue().getBusinessDigest())
                .isEqualTo(digestResolver.resolve(resolvedPublisher, "ORD-1", new HandlerPayload("demo")));
    }

    @Test
    void shouldFailWhenStrictBusinessDigestEnabledButTemplateMissing() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getProducer().setStrictBusinessDigest(true);
        ReliableMessageProperties.Publisher publisher = new ReliableMessageProperties.Publisher();
        publisher.setType("ORDER_PAID");
        properties.getPublishers().put("orderPaid", publisher);
        ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = new ReliableMessageProperties.Kafka.KafkaBinding();
        kafkaBinding.setTopic("publisher-order-topic");
        properties.getKafka().getBindings().put("orderPaid", kafkaBinding);
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = new ReliableMessageProperties.Kafka.KafkaPublisher();
        kafkaPublisher.setBinding("orderPaid");
        properties.getKafka().getPublishers().put("orderPaid", kafkaPublisher);

        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(
                mock(ReliableMessageGateway.class),
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment()),
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper())
        );

        assertThatThrownBy(() -> gateway.sendSync("orderPaid", "ORD-1", new HandlerPayload("demo")))
                .isInstanceOf(ReliableMessageConfigurationException.class)
                .hasMessageContaining("businessDigestTemplate");
    }

    @Test
    void shouldFailWhenNamedPublisherMissing() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        ConfiguredReliableMessageGateway gateway = new ConfiguredReliableMessageGateway(
                mock(ReliableMessageGateway.class),
                new KafkaConfiguredPublisherResolver(properties, new org.springframework.core.env.StandardEnvironment()),
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper())
        );
        assertThatThrownBy(() -> gateway.sendSync("missingPublisher", "ORD-1", new HandlerPayload("demo")))
                .isInstanceOf(ReliableMessageConfigurationException.class)
                .hasMessageContaining("未找到逻辑发布器配置");
    }

    @Test
    void shouldFailWhenKafkaBindingAndTopicConfiguredTogether() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("不能同时配置 binding 和 topic");
                });
    }

    @Test
    void shouldPropagateKafkaClientIdPrefixIntoListenerDefinition() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, AnnotatedSubscriptionConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.payment.topic=payment-topic",
                        "quick.reliable-message.kafka.subscriptions.payment.binding=payment",
                        "quick.reliable-message.kafka.subscriptions.payment.group=payment-group",
                        "quick.reliable-message.kafka.subscriptions.payment.client-id-prefix=payment-client"
                )
                .run(context -> {
                    ListenerDefinition definition = context.getBean(ReliableMessageListenerRegistrar.class)
                            .getListenerRegistry()
                            .getBySubscription("payment-topic", "payment-group")
                            .definition();
                    assertThat(definition.getClientIdPrefix()).isEqualTo("payment-client");
                });
    }

    @Test
    void shouldAllowMultipleMqInfrastructureWhenOnlyOneReliableMessageTransportActive() {
        contextRunner.withUserConfiguration(DualProviderInfrastructureConfiguration.class, MixedModeConfiguration.class)
                .withPropertyValues(
                        "quick.reliable-message.kafka.bindings.orderPaid.topic=demo-annotated-topic",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.binding=orderPaid",
                        "quick.reliable-message.kafka.subscriptions.orderPaid.group=demo-annotated-group"
                )
                .run(context -> assertThat(context.getStartupFailure()).isNull());
    }

    @Test
    void shouldFailWhenMultipleReliableMessageTransportProvidersDetectedInSameApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        JacksonAutoConfiguration.class,
                        JsonAutoConfiguration.class,
                        ReliableMessageCommonAutoConfiguration.class))
                .withUserConfiguration(DualReliableMessageTransportConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("同一应用至多接入一个 provider");
                    assertThat(context.getStartupFailure()).hasMessageContaining("kafka");
                    assertThat(context.getStartupFailure()).hasMessageContaining("pulsar");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class RequiredBeansConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ProducerFactory<String, String> producerFactory() {
            return mock(ProducerFactory.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory() {
            return mock(ConsumerFactory.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }

        @Bean
        org.redisson.api.RedissonClient redissonClient() {
            return mock(org.redisson.api.RedissonClient.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ProducerFactory<String, String> producerFactory() {
            return mock(ProducerFactory.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaAndMongoOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ProducerFactory<String, String> producerFactory() {
            return mock(ProducerFactory.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory() {
            return mock(ConsumerFactory.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaTemplateAndMongoOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ProducerFactory<String, String> producerFactory() {
            return mock(ProducerFactory.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ConsumerOnlyInfrastructureConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory() {
            return mock(ConsumerFactory.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class PulsarProducerInfrastructureConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        PulsarTemplate<String> pulsarTemplate() {
            return mock(PulsarTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        PulsarProducerFactory<String> pulsarProducerFactory() {
            return mock(PulsarProducerFactory.class);
        }

        @Bean
        PulsarClient pulsarClient() {
            return mock(PulsarClient.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class PulsarConsumerInfrastructureConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        PulsarConsumerFactory<String> pulsarConsumerFactory() {
            return mock(PulsarConsumerFactory.class);
        }

        @Bean
        PulsarClient pulsarClient() {
            return mock(PulsarClient.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class RabbitmqInfrastructureConfiguration {

        @Bean
        RabbitTemplate rabbitTemplate() {
            return mock(RabbitTemplate.class);
        }

        @Bean
        ConnectionFactory rabbitConnectionFactory() {
            return mock(ConnectionFactory.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class RocketmqInfrastructureConfiguration {

        @Bean
        RocketMQTemplate rocketMQTemplate() {
            RocketMQTemplate template = mock(RocketMQTemplate.class);
            org.apache.rocketmq.client.producer.DefaultMQProducer producer = mock(org.apache.rocketmq.client.producer.DefaultMQProducer.class);
            when(template.getProducer()).thenReturn(producer);
            return template;
        }

        @Bean
        RocketMQProperties rocketMQProperties() {
            RocketMQProperties properties = new RocketMQProperties();
            properties.setNameServer("127.0.0.1:9876");
            return properties;
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DualProviderInfrastructureConfiguration extends RequiredBeansConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        PulsarTemplate<String> pulsarTemplate() {
            return mock(PulsarTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        PulsarProducerFactory<String> pulsarProducerFactory() {
            return mock(PulsarProducerFactory.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        PulsarConsumerFactory<String> pulsarConsumerFactory() {
            return mock(PulsarConsumerFactory.class);
        }

        @Bean
        PulsarClient pulsarClient() {
            return mock(PulsarClient.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DualReliableMessageTransportConfiguration {

        @Bean
        MessageTransportSender kafkaTransportSender() {
            return new TestMessageTransportSender("kafka");
        }

        @Bean
        MessageTransportSender pulsarTransportSender() {
            return new TestMessageTransportSender("pulsar");
        }

        @Bean
        MessageTransportConsumerBinder kafkaTransportConsumerBinder() {
            return new TestMessageTransportConsumerBinder("kafka");
        }
    }

    static class TestMessageTransportSender implements MessageTransportSender {

        private final String provider;

        TestMessageTransportSender(String provider) {
            this.provider = provider;
        }

        @Override
        public String provider() {
            return provider;
        }

        @Override
        public CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
            return CompletableFuture.completedFuture(new TransportSendResult(message.getTopic(), null, null));
        }
    }

    static class TestMessageTransportConsumerBinder implements MessageTransportConsumerBinder {

        private final String provider;

        TestMessageTransportConsumerBinder(String provider) {
            this.provider = provider;
        }

        @Override
        public String provider() {
            return provider;
        }

        @Override
        public List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                                         MessageTransportBatchListener batchListener,
                                                         TransportConsumerRebalanceListener rebalanceListener) {
            return List.of();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MixedModeConfiguration {

        @Bean
        AnnotatedSampleListener annotatedSampleListener() {
            return new AnnotatedSampleListener();
        }

        @Bean("explicitHandler")
        ExplicitHandler explicitHandler() {
            return new ExplicitHandler();
        }

        @Bean
        ListenerDefinition explicitHandlerDefinition() {
            return ListenerDefinition.forHandler("explicitHandler", HandlerPayload.class)
                    .id("explicitHandlerDefinition")
                    .topic("demo-handler-topic")
                    .group("demo-handler-group")
                    .timeout(Duration.ofSeconds(10))
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DuplicateSubscriptionConfiguration {

        @Bean
        FirstDuplicateListener firstDuplicateListener() {
            return new FirstDuplicateListener();
        }

        @Bean
        SecondDuplicateListener secondDuplicateListener() {
            return new SecondDuplicateListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class AnnotatedSubscriptionConfiguration {

        @Bean
        PaymentListener paymentListener() {
            return new PaymentListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MessageOnlyAnnotatedConfiguration {

        @Bean
        MessageOnlyAnnotatedListener messageOnlyAnnotatedListener() {
            return new MessageOnlyAnnotatedListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MessageOnlyFallbackConfiguration {

        @Bean
        MessageOnlyFallbackListener messageOnlyFallbackListener() {
            return new MessageOnlyFallbackListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MessageOnlyMissingPayloadTypeConfiguration {

        @Bean
        MessageOnlyMissingPayloadTypeListener messageOnlyMissingPayloadTypeListener() {
            return new MessageOnlyMissingPayloadTypeListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ComposedSubscriptionConfiguration {

        @Bean
        ComposedSubscriptionListener composedSubscriptionListener() {
            return new ComposedSubscriptionListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MissingSubscriptionConfiguration {

        @Bean
        MissingSubscriptionListener missingSubscriptionListener() {
            return new MissingSubscriptionListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExplicitHandlerDefinitionConfiguration {

        @Bean("explicitHandler")
        ExplicitHandler explicitHandler() {
            return new ExplicitHandler();
        }

        @Bean
        ListenerDefinition explicitHandlerDefinition() {
            return ListenerDefinition.forHandler("explicitHandler", HandlerPayload.class)
                    .id("explicitHandlerDefinition")
                    .topic("explicit-handler-topic")
                    .group("explicit-handler-group")
                    .concurrency(2)
                    .timeout(Duration.ofSeconds(12))
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HandlerDefinitionSubscriptionConfiguration {

        @Bean("subscriptionHandler")
        SubscriptionHandler subscriptionHandler() {
            return new SubscriptionHandler();
        }

        @Bean
        ListenerDefinition subscriptionHandlerDefinition() {
            return ListenerDefinition.forHandler("subscriptionHandler", HandlerPayload.class)
                    .id("subscriptionHandlerDefinition")
                    .subscription("inventory")
                    .concurrency(1)
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HandlerFailurePolicyOverrideConfiguration {

        @Bean("overrideHandler")
        SubscriptionHandler overrideHandler() {
            return new SubscriptionHandler();
        }

        @Bean
        ListenerDefinition overrideHandlerDefinition() {
            return ListenerDefinition.forHandler("overrideHandler", HandlerPayload.class)
                    .id("overrideHandlerDefinition")
                    .subscription("inventory")
                    .failurePolicy(ConsumerFailurePolicy.BLOCK)
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HandlerPayloadMismatchConfiguration {

        @Bean("mismatchHandler")
        ExplicitHandler mismatchHandler() {
            return new ExplicitHandler();
        }

        @Bean
        ListenerDefinition mismatchHandlerDefinition() {
            return ListenerDefinition.forHandler("mismatchHandler", AnnotatedPayload.class)
                    .id("mismatchHandlerDefinition")
                    .topic("mismatch-topic")
                    .group("mismatch-group")
                    .timeout(Duration.ofSeconds(10))
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class LazyListenerConfiguration {

        static final AtomicInteger annotatedInstantiationCount = new AtomicInteger();
        static final AtomicInteger handlerInstantiationCount = new AtomicInteger();

        @Bean
        @Lazy
        LazyAnnotatedListener lazyAnnotatedListener() {
            return new LazyAnnotatedListener();
        }

        @Bean("lazyHandler")
        @Lazy
        LazyHandler lazyHandler() {
            return new LazyHandler();
        }

        @Bean
        ListenerDefinition lazyHandlerDefinition() {
            return ListenerDefinition.forHandler("lazyHandler", LazyPayload.class)
                    .id("lazyHandlerDefinition")
                    .topic("lazy-handler-topic")
                    .group("lazy-handler-group")
                    .build();
        }

        static class LazyAnnotatedListener {

            LazyAnnotatedListener() {
                annotatedInstantiationCount.incrementAndGet();
            }

            @ReliableMessageListener(subscription = "lazyAnnotated")
            public void onMessage(LazyPayload payload) {
            }
        }

        static class LazyHandler implements ReliableMessageHandler<LazyPayload> {

            LazyHandler() {
                handlerInstantiationCount.incrementAndGet();
            }

            @Override
            public void handle(ReliableMessage<LazyPayload> message) {
            }
        }

        record LazyPayload(String orderNo) {
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ConsumerOnlyConfiguration {

        @Bean
        ConsumerOnlyListener consumerOnlyListener() {
            return new ConsumerOnlyListener();
        }
    }

    static class AnnotatedSampleListener {

        @ReliableMessageListener(subscription = "orderPaid")
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class PaymentListener {

        @ReliableMessageListener(subscription = "payment")
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class MessageOnlyAnnotatedListener {

        @ReliableMessageListener(subscription = "messageOnly")
        public void handle(ReliableMessage<AnnotatedPayload> message) {
        }
    }

    static class MessageOnlyFallbackListener {

        @ReliableMessageListener(subscription = "messageFallback", payloadType = AnnotatedPayload.class)
        public void handle(ReliableMessage<?> message) {
        }
    }

    static class MessageOnlyMissingPayloadTypeListener {

        @ReliableMessageListener(subscription = "messageWildcard")
        public void handle(ReliableMessage<?> message) {
        }
    }

    static class ComposedSubscriptionListener {

        @OrderPaidSubscription
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class MissingSubscriptionListener {

        @ReliableMessageListener(subscription = "missing")
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class FirstDuplicateListener {

        @ReliableMessageListener(subscription = "first")
        public void first(AnnotatedPayload payload) {
        }
    }

    static class SecondDuplicateListener {

        @ReliableMessageListener(subscription = "second")
        public void second(AnnotatedPayload payload) {
        }
    }

    static class ConsumerOnlyListener {

        @ReliableMessageListener(subscription = "consumerOnly")
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class ExplicitHandler implements ReliableMessageHandler<HandlerPayload> {

        @Override
        public void handle(ReliableMessage<HandlerPayload> message) {
        }
    }

    static class SubscriptionHandler implements ReliableMessageHandler<HandlerPayload> {

        @Override
        public void handle(ReliableMessage<HandlerPayload> message) {
        }
    }

    @Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @ReliableMessageListener(subscription = "orderPaid")
    @interface OrderPaidSubscription {
    }

    @Configuration(proxyBeanMethods = false)
    static class RabbitmqListenerConfiguration {

        @Bean
        RabbitmqOrderPaidListener rabbitmqOrderPaidListener() {
            return new RabbitmqOrderPaidListener();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class RocketmqListenerConfiguration {

        @Bean
        RocketmqOrderPaidListener rocketmqOrderPaidListener() {
            return new RocketmqOrderPaidListener();
        }
    }

    static class RabbitmqOrderPaidListener {

        @ReliableMessageListener(subscription = "orderPaid")
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class RocketmqOrderPaidListener {

        @ReliableMessageListener(subscription = "orderPaid")
        public void handle(AnnotatedPayload payload) {
        }
    }

    record AnnotatedPayload(String content) {
    }

    record HandlerPayload(String content) {
    }
}
