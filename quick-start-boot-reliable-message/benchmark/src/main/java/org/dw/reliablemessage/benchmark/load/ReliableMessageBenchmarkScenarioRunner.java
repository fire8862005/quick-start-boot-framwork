package org.dw.reliablemessage.benchmark.load;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.benchmark.app.BenchmarkMessagePayload;
import org.dw.reliablemessage.benchmark.app.BenchmarkMessageTracker;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.dw.reliablemessage.benchmark.app.ReliableMessageBenchmarkApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * reliable-message benchmark 场景执行器。
 */
public class ReliableMessageBenchmarkScenarioRunner {

    public ReliableMessageBenchmarkExecution run(ReliableMessageBenchmarkScenario scenario, Path outputDirectory) throws Exception {
        try (BenchmarkRuntime runtime = BenchmarkRuntime.start(scenario)) {
            runtime.awaitConsumerReady();
            runWarmup(runtime.gateway(), scenario);

            String measureRunId = "measure-" + UUID.randomUUID();
            runtime.messageTracker().activateRun(measureRunId);
            try (ReliableMessageResourceSampler resourceSampler = new ReliableMessageResourceSampler()) {
                resourceSampler.start();
                PhaseResult phaseResult = runMeasure(runtime.gateway(), scenario, measureRunId);
                boolean handledCompleted = runtime.messageTracker().awaitHandled(
                        phaseResult.sentMessages(),
                        Duration.ofSeconds(scenario.awaitSeconds())
                );
                if (!handledCompleted && phaseResult.sentMessages() > 0) {
                    System.err.println(runtime.buildDiagnostics(phaseResult.sentMessages()));
                }
                ReliableMessageResourceMetrics resourceMetrics = resourceSampler.stopAndSnapshot();
                ReliableMessageBenchmarkResult result = new ReliableMessageBenchmarkResult(
                        scenario,
                        phaseResult.sentMessages(),
                        runtime.messageTracker().handledMessages(),
                        phaseResult.errorCount(),
                        phaseResult.sentMessages() / (double) scenario.measureSeconds(),
                        resourceMetrics.averageCpuLoad(),
                        resourceMetrics.averageThreadCount(),
                        ReliableMessageLatencyMetrics.fromNanos(runtime.messageTracker().latenciesNanos())
                );
                ReliableMessageBenchmarkReportFiles reportFiles =
                        new ReliableMessageBenchmarkReportWriter().write(result, outputDirectory, runtime.objectMapper());
                runtime.messageTracker().clear();
                return new ReliableMessageBenchmarkExecution(result, reportFiles);
            }
        }
    }

    private void runWarmup(ReliableMessageGateway gateway, ReliableMessageBenchmarkScenario scenario) throws Exception {
        executePhase(gateway, scenario, "warmup-" + UUID.randomUUID(), false);
    }

    private PhaseResult runMeasure(ReliableMessageGateway gateway,
                                   ReliableMessageBenchmarkScenario scenario,
                                   String runId) throws Exception {
        return executePhase(gateway, scenario, runId, true);
    }

    private PhaseResult executePhase(ReliableMessageGateway gateway,
                                     ReliableMessageBenchmarkScenario scenario,
                                     String runId,
                                     boolean countResult) throws Exception {
        ExecutorService senderExecutor = Executors.newFixedThreadPool(scenario.senderThreads(), runnable -> {
            Thread thread = new Thread(runnable, "reliable-message-benchmark-sender");
            thread.setDaemon(true);
            return thread;
        });
        AtomicLong sentMessages = new AtomicLong();
        AtomicLong errorCount = new AtomicLong();
        AtomicLong sequenceGenerator = new AtomicLong();
        CountDownLatch readyLatch = new CountDownLatch(scenario.senderThreads());
        CountDownLatch startLatch = new CountDownLatch(1);
        Instant deadline = Instant.now().plusSeconds(countResult ? scenario.measureSeconds() : scenario.warmupSeconds());
        String content = fixedContent(scenario.messageSize());

        for (int index = 0; index < scenario.senderThreads(); index++) {
            senderExecutor.submit(() -> {
                readyLatch.countDown();
                awaitLatch(startLatch);
                while (Instant.now().isBefore(deadline)) {
                    long sequence = sequenceGenerator.incrementAndGet();
                    BenchmarkMessagePayload payload = new BenchmarkMessagePayload(
                            runId,
                            sequence,
                            System.nanoTime(),
                            content
                    );
                    String messageKey = runId + "-partition-" + (sequence % Math.max(1, scenario.topicPartitions())) + "-" + sequence;
                    ReliableMessage<BenchmarkMessagePayload> message = ReliableMessage.of(
                            "reliable-message-benchmark",
                            "BENCHMARK",
                            "DEFAULT",
                            messageKey,
                            payload
                    );
                    message.setHeader(new ReliableMessageHeader(null, null, "reliable-message-benchmark", null, Instant.now()));
                    try {
                        ReliableMessageSendResult sendResult = gateway.sendSync(message);
                        if (countResult && sendResult.success()) {
                            sentMessages.incrementAndGet();
                        } else if (countResult) {
                            errorCount.incrementAndGet();
                        }
                    } catch (Exception exception) {
                        if (countResult) {
                            errorCount.incrementAndGet();
                        }
                    }
                }
            });
        }

        readyLatch.await(10, TimeUnit.SECONDS);
        startLatch.countDown();
        senderExecutor.shutdown();
        senderExecutor.awaitTermination((countResult ? scenario.measureSeconds() : scenario.warmupSeconds()) + scenario.awaitSeconds(),
                TimeUnit.SECONDS);
        return new PhaseResult(sentMessages.get(), errorCount.get());
    }

    private String fixedContent(int messageSize) {
        int contentLength = Math.max(0, messageSize - 64);
        return "x".repeat(contentLength);
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private record PhaseResult(long sentMessages, long errorCount) {
    }

    private static final class BenchmarkRuntime implements AutoCloseable {

        private static final DockerImageName KAFKA_IMAGE = DockerImageName.parse("confluentinc/cp-kafka:7.6.1");
        private static final DockerImageName MONGODB_IMAGE = DockerImageName.parse("mongo:7.0");
        private static final String BENCHMARK_TOPIC = "reliable-message-benchmark";

        private final KafkaContainer kafkaContainer;
        private final MongoDBContainer mongoDbContainer;
        private final ReliableMessageBenchmarkScenario scenario;
        private final ConfigurableApplicationContext applicationContext;

        private BenchmarkRuntime(KafkaContainer kafkaContainer,
                                 MongoDBContainer mongoDbContainer,
                                 ReliableMessageBenchmarkScenario scenario,
                                 ConfigurableApplicationContext applicationContext) {
            this.kafkaContainer = kafkaContainer;
            this.mongoDbContainer = mongoDbContainer;
            this.scenario = scenario;
            this.applicationContext = applicationContext;
        }

        private static BenchmarkRuntime start(ReliableMessageBenchmarkScenario scenario) {
            KafkaContainer kafkaContainer = new KafkaContainer(KAFKA_IMAGE).withStartupTimeout(Duration.ofSeconds(60));
            MongoDBContainer mongoDbContainer = new MongoDBContainer(MONGODB_IMAGE).withStartupTimeout(Duration.ofSeconds(60));
            kafkaContainer.start();
            mongoDbContainer.start();
            ensureTopicExists(kafkaContainer, scenario);
            ConfigurableApplicationContext applicationContext = new SpringApplicationBuilder(ReliableMessageBenchmarkApplication.class)
                    .web(WebApplicationType.NONE)
                    .properties(startupProperties(kafkaContainer, mongoDbContainer, scenario))
                    .run();
            return new BenchmarkRuntime(kafkaContainer, mongoDbContainer, scenario, applicationContext);
        }

        private static Map<String, Object> startupProperties(KafkaContainer kafkaContainer,
                                                             MongoDBContainer mongoDbContainer,
                                                             ReliableMessageBenchmarkScenario scenario) {
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("spring.kafka.bootstrap-servers", kafkaContainer.getBootstrapServers());
            properties.put("spring.kafka.consumer.auto-offset-reset", "earliest");
            properties.put("spring.kafka.consumer.key-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
            properties.put("spring.kafka.consumer.value-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
            properties.put("spring.kafka.producer.key-serializer", "org.apache.kafka.common.serialization.StringSerializer");
            properties.put("spring.kafka.producer.value-serializer", "org.apache.kafka.common.serialization.StringSerializer");
            properties.put("spring.data.mongodb.uri", mongoDbContainer.getReplicaSetUrl("reliable_message_benchmark_" + System.currentTimeMillis()));
            properties.put("spring.autoconfigure.exclude", "org.redisson.spring.starter.RedissonAutoConfigurationV2");
            properties.put("quick.reliable-message.enabled", "true");
            properties.put("quick.reliable-message.source-system", "reliable-message-benchmark");
            properties.put("quick.reliable-message.consumer.auto-startup", "true");
            properties.put("quick.reliable-message.consumer.business-executor-threads", String.valueOf(scenario.businessThreads()));
            properties.put("quick.reliable-message.consumer.default-timeout", "30s");
            properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
            properties.put("quick.reliable-message.consumer.batch-commit-size", String.valueOf(scenario.batchCommitSize()));
            properties.put("quick.reliable-message.compensation.enabled", "false");
            properties.put("quick.reliable-message.benchmark.listener-concurrency", String.valueOf(scenario.listenerConcurrency()));
            properties.put("logging.level.root", "WARN");
            properties.put("logging.level.org.dw.reliablemessage", "WARN");
            return properties;
        }

        private static void ensureTopicExists(KafkaContainer kafkaContainer, ReliableMessageBenchmarkScenario scenario) {
            Map<String, Object> properties = Map.of(
                    AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers()
            );
            try (AdminClient adminClient = AdminClient.create(properties)) {
                adminClient.createTopics(java.util.List.of(new NewTopic(BENCHMARK_TOPIC, scenario.topicPartitions(), (short) 1)))
                        .all()
                        .get(30, TimeUnit.SECONDS);
            } catch (Exception exception) {
                // topic 已存在时 Kafka 会直接返回异常，这里只需要保证后续 benchmark 可以继续执行。
                String message = exception.getMessage();
                if (message == null || !message.contains("TopicExistsException")) {
                    throw new IllegalStateException("预创建 benchmark topic 失败", exception);
                }
            }
        }

        private void awaitConsumerReady() {
            ReliableMessageConsumerLifecycle lifecycle = applicationContext.getBean(ReliableMessageConsumerLifecycle.class);
            ReliableMessageListenerRegistrar listenerRegistrar = applicationContext.getBean(ReliableMessageListenerRegistrar.class);
            long deadline = System.currentTimeMillis() + 10_000L;
            while (System.currentTimeMillis() < deadline) {
                if (lifecycle.isRunning()) {
                    // lifecycle 进入 running 只代表 container 已启动，
                    // benchmark 在短采样窗口下还需要再给分区分配和首轮 poll 一点稳定时间。
                    sleepSilently(2_000L);
                    return;
                }
                sleepSilently(100L);
            }
            throw new IllegalStateException("benchmark consumer 未在超时时间内进入 running 状态，监听器数量="
                    + listenerRegistrar.getListenerRegistry().size());
        }

        private ReliableMessageGateway gateway() {
            return applicationContext.getBean(ReliableMessageGateway.class);
        }

        private BenchmarkMessageTracker messageTracker() {
            return applicationContext.getBean(BenchmarkMessageTracker.class);
        }

        private ObjectMapper objectMapper() {
            return applicationContext.getBean(ObjectMapper.class);
        }

        private String buildDiagnostics(long expectedMessages) {
            ReliableMessageListenerRegistrar listenerRegistrar = applicationContext.getBean(ReliableMessageListenerRegistrar.class);
            ReliableMessageConsumerLifecycle lifecycle = applicationContext.getBean(ReliableMessageConsumerLifecycle.class);
            MongoTemplate mongoTemplate = applicationContext.getBean(MongoTemplate.class);
            long consumerLogCount = countCollection(mongoTemplate, ReliableMessageCollections.CONSUMER_LOG);
            long consumerWorkLogCount = countCollection(mongoTemplate, ReliableMessageCollections.CONSUMER_WORK_LOG);
            long consumerOffsetCount = countCollection(mongoTemplate, ReliableMessageCollections.CONSUMER_OFFSET_LOG);
            long archivedLogCount = countCollection(mongoTemplate, ReliableMessageCollections.ARCHIVED_LOG);
            org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator orchestrator =
                    applicationContext.getBean(org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator.class);
            @SuppressWarnings("unchecked")
            java.util.Set<java.util.concurrent.CompletableFuture<?>> inFlightTasks =
                    (java.util.Set<java.util.concurrent.CompletableFuture<?>>) readField(orchestrator, "inFlightTasks");
            long kafkaCommittedOffset = currentCommittedOffset(listenerRegistrar);
            long kafkaEndOffset = currentEndOffset();
            List<ConsumerWorkRecord> latestWorkRecords = mongoTemplate.find(
                    org.springframework.data.mongodb.core.query.Query.query(new org.springframework.data.mongodb.core.query.Criteria())
                            .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                            .limit(5),
                    ConsumerWorkRecord.class,
                    ReliableMessageCollections.CONSUMER_WORK_LOG
            );
            return """
                    [benchmark-diagnostics]
                    expectedMessages=%d
                    handledMessages=%d
                    listenerRegistrySize=%d
                    listenerIds=%s
                    consumerLifecycleRunning=%s
                    consumerLogCount=%d
                    consumerWorkLogCount=%d
                    consumerOffsetCount=%d
                    archivedLogCount=%d
                    inFlightTaskCount=%d
                    kafkaCommittedOffset=%d
                    kafkaEndOffset=%d
                    latestConsumerWork=%s
                    """.formatted(
                    expectedMessages,
                    messageTracker().handledMessages(),
                    listenerRegistrar.getListenerRegistry().size(),
                    listenerRegistrar.getListenerRegistry().listeners().stream()
                            .map(registeredListener -> registeredListener.definition().getId())
                            .toList(),
                    lifecycle.isRunning(),
                    consumerLogCount,
                    consumerWorkLogCount,
                    consumerOffsetCount,
                    archivedLogCount,
                    inFlightTasks == null ? -1 : inFlightTasks.size(),
                    kafkaCommittedOffset,
                    kafkaEndOffset,
                    latestWorkRecords.stream()
                            .map(record -> record.code() + ":" + record.result())
                            .toList()
            );
        }

        private long countCollection(MongoTemplate mongoTemplate, String collectionName) {
            return mongoTemplate.collectionExists(collectionName) ? mongoTemplate.getCollection(collectionName).countDocuments() : 0L;
        }

        private Object readField(Object target, String fieldName) {
            try {
                java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(target);
            } catch (Exception exception) {
                return null;
            }
        }

        private long currentCommittedOffset(ReliableMessageListenerRegistrar listenerRegistrar) {
            Map<String, Object> properties = Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
            try (AdminClient adminClient = AdminClient.create(properties)) {
                String groupId = listenerRegistrar.getListenerRegistry().listeners().stream()
                        .findFirst()
                        .map(registeredListener -> registeredListener.definition().getGroup())
                        .orElse(null);
                if (groupId == null) {
                    return -1L;
                }
                Map<TopicPartition, OffsetAndMetadata> offsets = adminClient.listConsumerGroupOffsets(groupId)
                        .partitionsToOffsetAndMetadata()
                        .get(10, TimeUnit.SECONDS);
                long committedOffset = 0L;
                for (int partition = 0; partition < scenario.topicPartitions(); partition++) {
                    committedOffset += offsets.getOrDefault(new TopicPartition(BENCHMARK_TOPIC, partition), new OffsetAndMetadata(0L)).offset();
                }
                return committedOffset;
            } catch (Exception exception) {
                return -2L;
            }
        }

        private long currentEndOffset() {
            Map<String, Object> properties = Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
            try (AdminClient adminClient = AdminClient.create(properties)) {
                long endOffset = 0L;
                for (int partition = 0; partition < scenario.topicPartitions(); partition++) {
                    TopicPartition topicPartition = new TopicPartition(BENCHMARK_TOPIC, partition);
                    ListOffsetsResult.ListOffsetsResultInfo offsetInfo = adminClient.listOffsets(
                            Map.of(topicPartition, OffsetSpec.latest())
                    ).partitionResult(topicPartition).get(10, TimeUnit.SECONDS);
                    endOffset += offsetInfo.offset();
                }
                return endOffset;
            } catch (Exception exception) {
                return -2L;
            }
        }

        @Override
        public void close() {
            applicationContext.close();
            kafkaContainer.stop();
            mongoDbContainer.stop();
        }

        private void sleepSilently(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
