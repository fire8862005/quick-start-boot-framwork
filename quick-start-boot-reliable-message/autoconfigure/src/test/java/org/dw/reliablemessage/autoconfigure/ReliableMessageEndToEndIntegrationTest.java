package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.kafka.api.nativeaccess.KafkaNativeAccess;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 可靠消息真实中间件端到端测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class ReliableMessageEndToEndIntegrationTest {

    private static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"))
            .withStartupTimeout(Duration.ofSeconds(60));
    private static final MongoDBContainer MONGODB = new MongoDBContainer(DockerImageName.parse("mongo:7.0"))
            .withStartupTimeout(Duration.ofSeconds(60));
    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.2.4-alpine"))
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofSeconds(60));

    private void ensureContainersStarted() {
        if (!KAFKA.isRunning()) {
            KAFKA.start();
        }
        if (!MONGODB.isRunning()) {
            MONGODB.start();
        }
        if (!REDIS.isRunning()) {
            REDIS.start();
        }
    }

    @Test
    void shouldSendConsumeAndPersistLogsAgainstRealKafkaMongoAndRedis() {
        try (ConfigurableApplicationContext context = startApplicationContext(false)) {
            MongoTemplate mongoTemplate = context.getBean(MongoTemplate.class);
            clearCollections(mongoTemplate);

            ReliableMessageGateway gateway = context.getBean(ReliableMessageGateway.class);

            ReliableMessage<AnnotatedPayload> annotatedMessage = ReliableMessage.of(
                    "reliable-message-it-annotated",
                    "ANNOTATED",
                    "DEFAULT",
                    "ORD-1001",
                    new AnnotatedPayload("ORD-1001", "annotated")
            );
            annotatedMessage.setHeader(new ReliableMessageHeader(null, null, "integration-test", null, Instant.now()));

            ReliableMessage<HandlerPayload> handlerMessage = ReliableMessage.of(
                    "reliable-message-it-handler",
                    "HANDLER",
                    "DEFAULT",
                    "ORD-1002",
                    new HandlerPayload("ORD-1002", "handler")
            );
            handlerMessage.setHeader(new ReliableMessageHeader(null, null, "integration-test", null, Instant.now()));

            assertThat(gateway.sendSync(annotatedMessage).success()).isTrue();
            assertThat(gateway.sendSync(handlerMessage).success()).isTrue();

            awaitCollectionSize(mongoTemplate, ReliableMessageCollections.ARCHIVED_LOG, 2, Duration.ofSeconds(20));

            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.ARCHIVED_LOG)).hasSize(2);
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.PROCESSING_LOG)).isEmpty();
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.PRODUCER_REQUEST_LOG)).hasSize(2);
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.DEAD_LOG)).isEmpty();
        }
    }

    @Test
    void shouldMoveExpiredProcessingRecordToDeadLog() {
        try (ConfigurableApplicationContext context = startApplicationContext(true)) {
            MongoTemplate mongoTemplate = context.getBean(MongoTemplate.class);
            clearCollections(mongoTemplate);
            ProducerLogStore producerLogStore = context.getBean(ProducerLogStore.class);
            ReliableMessageCompensationService compensationService = context.getBean(ReliableMessageCompensationService.class);
            ReliableMessageNormalizer normalizer = context.getBean(ReliableMessageNormalizer.class);
            ReliableMessageRecordFactory recordFactory = context.getBean(ReliableMessageRecordFactory.class);

            ReliableMessage<AnnotatedPayload> staleMessage = ReliableMessage.of(
                    "reliable-message-it-dead",
                    "DEAD_CASE",
                    "DEFAULT",
                    "ORD-DEAD-1",
                    new AnnotatedPayload("ORD-DEAD-1", "dead")
            );
            staleMessage.setHeader(new ReliableMessageHeader(null, null, "integration-test", null, Instant.now().minus(Duration.ofMinutes(2))));

            ReliableMessage<?> normalized = ReliableMessage.statusChangedTo(
                    normalizer.normalize(staleMessage),
                    ReliableMessageStatus.FAIL
            );
            ProcessingMessageRecord baseRecord = recordFactory.buildProcessingRecord(normalized);
            ProcessingMessageRecord processingRecord = new ProcessingMessageRecord(
                    baseRecord.id(),
                    baseRecord.businessDigest(),
                    baseRecord.messageId(),
                    baseRecord.version(),
                    baseRecord.sourceMessageId(),
                    baseRecord.topic(),
                    baseRecord.partition(),
                    baseRecord.offset(),
                    baseRecord.type(),
                    baseRecord.subtype(),
                    baseRecord.messageKey(),
                    2,
                    false,
                    ReliableMessageStatus.FAIL,
                    ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                    baseRecord.messageJson(),
                    null,
                    null,
                    Instant.now().minus(Duration.ofMinutes(2)),
                    baseRecord.createdAt()
            );
            producerLogStore.saveProcessingRecord(processingRecord);

            compensationService.scanAndCompensate();

            awaitCollectionSize(mongoTemplate, ReliableMessageCollections.DEAD_LOG, 1, Duration.ofSeconds(10));

            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.DEAD_LOG)).hasSize(1);
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.PROCESSING_LOG)).isEmpty();
        }
    }

    @Test
    void shouldNotPersistFrameworkLogsWhenSendingViaKafkaNativeAccess() throws Exception {
        try (ConfigurableApplicationContext context = startApplicationContext(false)) {
            MongoTemplate mongoTemplate = context.getBean(MongoTemplate.class);
            clearCollections(mongoTemplate);
            KafkaNativeAccess nativeAccess = context.getBean(KafkaNativeAccess.class);

            nativeAccess.kafkaTemplate()
                    .orElseThrow()
                    .send("reliable-message-it-native", "ORD-N-1001", "{\"orderNo\":\"ORD-N-1001\",\"content\":\"native\"}")
                    .get();

            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.PRODUCER_REQUEST_LOG)).isEmpty();
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.PROCESSING_LOG)).isEmpty();
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.ARCHIVED_LOG)).isEmpty();
            assertThat(mongoTemplate.findAll(Object.class, ReliableMessageCollections.DEAD_LOG)).isEmpty();
        }
    }

    private ConfigurableApplicationContext startApplicationContext(boolean compensationEnabled) {
        ensureContainersStarted();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("spring.kafka.bootstrap-servers", KAFKA.getBootstrapServers());
        properties.put("spring.kafka.consumer.auto-offset-reset", "earliest");
        properties.put("spring.kafka.consumer.key-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        properties.put("spring.kafka.consumer.value-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        properties.put("spring.kafka.producer.key-serializer", "org.apache.kafka.common.serialization.StringSerializer");
        properties.put("spring.kafka.producer.value-serializer", "org.apache.kafka.common.serialization.StringSerializer");
        properties.put("spring.data.mongodb.uri", MONGODB.getReplicaSetUrl("reliable_message_test"));
        properties.put("spring.autoconfigure.exclude", "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration");
        properties.put("quick.reliable-message.enabled", "true");
        properties.put("quick.reliable-message.source-system", "integration-test");
        properties.put("quick.reliable-message.consumer.auto-startup", "false");
        properties.put("quick.reliable-message.kafka.subscriptions.annotatedIntegration.topic", "reliable-message-it-annotated");
        properties.put("quick.reliable-message.kafka.subscriptions.annotatedIntegration.group", "reliable-message-it-annotated-group");
        properties.put("quick.reliable-message.consumer.default-timeout", "5s");
        properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
        // 发送归档测试不需要补偿线程参与，否则会与超激进的测试阈值产生竞争。
        properties.put("quick.reliable-message.compensation.enabled", String.valueOf(compensationEnabled));
        properties.put("quick.reliable-message.compensation.scan-interval", "500ms");
        properties.put("quick.reliable-message.compensation.ready-resend-delay", "200ms");
        properties.put("quick.reliable-message.compensation.dead-after", "1s");
        properties.put("quick.reliable-message.compensation.max-retry-times", "1");
        properties.put("quick.reliable-message.compensation.batch-size", "50");
        properties.put("quick.reliable-message.compensation.lock-name", "quick:reliable-message:integration-test");
        properties.put("test.redis.host", REDIS.getHost());
        properties.put("test.redis.port", String.valueOf(REDIS.getMappedPort(6379)));

        return new SpringApplicationBuilder(TestApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties)
                .run();
    }

    private void clearCollections(MongoTemplate mongoTemplate) {
        for (String collection : List.of(
                ReliableMessageCollections.PRODUCER_REQUEST_LOG,
                ReliableMessageCollections.PROCESSING_LOG,
                ReliableMessageCollections.ARCHIVED_LOG,
                ReliableMessageCollections.DEAD_LOG,
                ReliableMessageCollections.CONSUMER_LOG,
                ReliableMessageCollections.CONSUMER_WORK_LOG,
                ReliableMessageCollections.CONSUMER_OFFSET_LOG
        )) {
            if (mongoTemplate.collectionExists(collection)) {
                mongoTemplate.dropCollection(collection);
            }
        }
    }

    private void awaitCollectionSize(MongoTemplate mongoTemplate, String collection, int expectedSize, Duration timeout) {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (mongoTemplate.findAll(Object.class, collection).size() >= expectedSize) {
                return;
            }
            sleepSilently(100L);
        }
        assertThat(mongoTemplate.findAll(Object.class, collection)).hasSize(expectedSize);
    }

    private void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    @SpringBootApplication
    @Import(TestSupportConfiguration.class)
    static class TestApplication {
    }

    @Configuration(proxyBeanMethods = false)
    static class TestSupportConfiguration {

        @Bean(destroyMethod = "shutdown")
        RedissonClient redissonClient(@org.springframework.beans.factory.annotation.Value("${test.redis.host}") String host,
                                      @org.springframework.beans.factory.annotation.Value("${test.redis.port}") int port) {
            Config config = new Config();
            config.useSingleServer()
                    .setAddress("redis://" + host + ":" + port);
            return Redisson.create(config);
        }

        @Bean
        AnnotatedIntegrationListener annotatedIntegrationListener() {
            return new AnnotatedIntegrationListener();
        }

        @Bean("handlerIntegrationListener")
        HandlerIntegrationListener handlerIntegrationListener() {
            return new HandlerIntegrationListener();
        }

        @Bean
        ListenerDefinition handlerListenerDefinition() {
            return ListenerDefinition.forHandler("handlerIntegrationListener", HandlerPayload.class)
                    .id("handlerIntegrationListenerDefinition")
                    .topic("reliable-message-it-handler")
                    .group("reliable-message-it-handler-group")
                    .build();
        }
    }

    static class AnnotatedIntegrationListener {

        @ReliableMessageListener(subscription = "annotatedIntegration")
        public void onMessage(AnnotatedPayload payload) {
        }
    }

    static class HandlerIntegrationListener implements ReliableMessageHandler<HandlerPayload> {

        @Override
        public void handle(ReliableMessage<HandlerPayload> message) {
        }
    }

    record AnnotatedPayload(String orderNo, String content) {
    }

    record HandlerPayload(String orderNo, String content) {
    }
}
