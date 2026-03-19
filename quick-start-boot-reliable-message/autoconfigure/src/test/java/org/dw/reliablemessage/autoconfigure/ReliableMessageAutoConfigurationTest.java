package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.kafka.clients.consumer.Consumer;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.redisson.api.RedissonClient;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import quick.start.boot.json.autoconfigure.JsonAutoConfiguration;

/**
 * 自动装配测试。
 */
class ReliableMessageAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    JacksonAutoConfiguration.class,
                    JsonAutoConfiguration.class,
                    ReliableMessageAutoConfiguration.class))
            .withPropertyValues(
                    "quick.reliable-message.enabled=true",
                    "quick.reliable-message.consumer.auto-startup=false"
            );

    @Test
    void shouldLoadReliableMessageStarterBeans() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, ListenerBeansConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(ReliableMessageListenerRegistrar.class);
                    assertThat(context).hasSingleBean(ConsumerRuntimeOrchestrator.class);
                    ListenerRegistry listenerRegistry = context.getBean(ReliableMessageListenerRegistrar.class).getListenerRegistry();
                    assertThat(listenerRegistry.size()).isEqualTo(2);
                });
    }

    @Test
    void shouldFailWhenMongoTemplateMissing() {
        contextRunner.withUserConfiguration(KafkaAndRedissonOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("ProducerLogStore");
                });
    }

    @Test
    void shouldFailWhenDuplicateTopicGroupDefined() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, DuplicateListenerConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNotNull();
                    assertThat(context.getStartupFailure()).hasMessageContaining("重复的 topic/group");
                });
    }

    @Test
    void shouldBindBatchCommitSizeIntoConsumerRuntimeOrchestrator() {
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, ListenerBeansConfiguration.class)
                .withPropertyValues("quick.reliable-message.consumer.batch-commit-size=7")
                .run(context -> {
                    ConsumerRuntimeOrchestrator orchestrator = context.getBean(ConsumerRuntimeOrchestrator.class);
                    assertThat(ReflectionTestUtils.getField(orchestrator, "batchCommitSize")).isEqualTo(7);
                });
    }

    @Test
    void shouldNotRequireDistributedLockWhenCompensationDisabled() {
        contextRunner.withUserConfiguration(KafkaAndMongoOnlyConfiguration.class)
                .withPropertyValues("quick.reliable-message.compensation.enabled=false")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).doesNotHaveBean(RedissonClient.class);
                    assertThat(context).doesNotHaveBean(ReliableMessageCompensationService.class);
                    assertThat(context).doesNotHaveBean(ReliableMessageCompensationLifecycle.class);
                });
    }

    @Test
    void shouldAllowProducerOnlyModeWithoutConsumerInfrastructure() {
        contextRunner.withUserConfiguration(KafkaTemplateAndMongoOnlyConfiguration.class)
                .withPropertyValues("quick.reliable-message.compensation.enabled=false")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(ReliableMessageGateway.class);
                    assertThat(context).hasSingleBean(ConsumerRuntimeOrchestrator.class);
                });
    }

    @Test
    void shouldLazyResolveListenerBeansUntilFirstInvocation() throws Exception {
        LazyListenerConfiguration.annotatedInstantiationCount.set(0);
        LazyListenerConfiguration.handlerInstantiationCount.set(0);
        contextRunner.withUserConfiguration(RequiredBeansConfiguration.class, LazyListenerConfiguration.class)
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

    @Configuration(proxyBeanMethods = false)
    static class RequiredBeansConfiguration {

        @SuppressWarnings("unchecked")
        @Bean
        KafkaTemplate<String, String> kafkaTemplate() {
            return Mockito.mock(KafkaTemplate.class);
        }

        @SuppressWarnings("unchecked")
        @Bean
        ConsumerFactory<String, String> consumerFactory() {
            ConsumerFactory<String, String> consumerFactory = Mockito.mock(ConsumerFactory.class);
            Consumer<String, String> consumer = Mockito.mock(Consumer.class);
            Mockito.when(consumerFactory.createConsumer(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(consumer);
            return consumerFactory;
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return Mockito.mock(MongoTemplate.class);
        }

        @Bean
        RedissonClient redissonClient() {
            return Mockito.mock(RedissonClient.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaAndRedissonOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return Mockito.mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory() {
            return Mockito.mock(ConsumerFactory.class);
        }

        @Bean
        RedissonClient redissonClient() {
            return Mockito.mock(RedissonClient.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaAndMongoOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return Mockito.mock(KafkaTemplate.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory() {
            ConsumerFactory<String, String> consumerFactory = Mockito.mock(ConsumerFactory.class);
            Consumer<String, String> consumer = Mockito.mock(Consumer.class);
            Mockito.when(consumerFactory.createConsumer(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(consumer);
            return consumerFactory;
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return Mockito.mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KafkaTemplateAndMongoOnlyConfiguration {

        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate() {
            return Mockito.mock(KafkaTemplate.class);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return Mockito.mock(MongoTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ListenerBeansConfiguration {

        @Bean
        AnnotatedSampleListener annotatedSampleListener() {
            return new AnnotatedSampleListener();
        }

        @Bean("handlerSample")
        HandlerSample handlerSample() {
            return new HandlerSample();
        }

        @Bean
        ListenerDefinition handlerDefinition() {
            return ListenerDefinition.forHandler("handlerSample", HandlerPayload.class)
                    .id("handlerSampleDefinition")
                    .topic("demo-handler-topic")
                    .group("demo-handler-group")
                    .timeout(Duration.ofSeconds(10))
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DuplicateListenerConfiguration {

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
    static class HandlerPayloadMismatchConfiguration {

        @Bean("mismatchHandler")
        HandlerSample mismatchHandler() {
            return new HandlerSample();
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

            @ReliableMessageListener(topic = "lazy-annotated-topic", group = "lazy-annotated-group", payloadType = LazyPayload.class)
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

    static class AnnotatedSampleListener {

        @ReliableMessageListener(topic = "demo-annotated-topic", group = "demo-annotated-group", payloadType = AnnotatedPayload.class)
        public void handle(AnnotatedPayload payload) {
        }
    }

    static class HandlerSample implements ReliableMessageHandler<HandlerPayload> {

        @Override
        public void handle(ReliableMessage<HandlerPayload> message) {
        }
    }

    static class FirstDuplicateListener {
        @ReliableMessageListener(topic = "duplicate-topic", group = "duplicate-group", payloadType = AnnotatedPayload.class)
        public void first(AnnotatedPayload payload) {
        }
    }

    static class SecondDuplicateListener {
        @ReliableMessageListener(topic = "duplicate-topic", group = "duplicate-group", payloadType = AnnotatedPayload.class)
        public void second(AnnotatedPayload payload) {
        }
    }

    record AnnotatedPayload(String content) {
    }

    record HandlerPayload(String content) {
    }
}
