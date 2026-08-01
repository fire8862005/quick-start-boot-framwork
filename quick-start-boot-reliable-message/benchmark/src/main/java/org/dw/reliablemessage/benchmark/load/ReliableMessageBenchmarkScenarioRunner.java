package org.dw.reliablemessage.benchmark.load;

import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.testcontainers.containers.Container;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageBody;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.benchmark.app.BenchmarkMessagePayload;
import org.dw.reliablemessage.benchmark.app.BenchmarkMessageTracker;
import org.dw.reliablemessage.benchmark.app.ReliableMessageBenchmarkApplication;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqDestination;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;

/**
 * reliable-message benchmark 场景执行器。
 */
public class ReliableMessageBenchmarkScenarioRunner {

    public ReliableMessageBenchmarkExecution run(ReliableMessageBenchmarkScenario scenario, Path outputDirectory)
            throws Exception {
        try (ProviderRuntime runtime = ProviderRuntime.start(scenario)) {
            runtime.awaitConsumerReady();
            executePhase(runtime.gateway(), scenario, false, "warmup-" + UUID.randomUUID());
            String runId = "measure-" + UUID.randomUUID();
            runtime.messageTracker().activateRun(runId);
            try (ReliableMessageResourceSampler sampler = new ReliableMessageResourceSampler()) {
                sampler.start();
                PhaseResult phaseResult = executePhase(runtime.gateway(), scenario, true, runId);
                boolean completed = runtime.messageTracker()
                    .awaitHandled(phaseResult.sentMessages(), Duration.ofSeconds(scenario.awaitSeconds()));
                ReliableMessageResourceMetrics resourceMetrics = sampler.stopAndSnapshot();
                ReliableMessageBenchmarkResult result = new ReliableMessageBenchmarkResult(scenario,
                        phaseResult.sentMessages(), runtime.messageTracker().handledMessages(),
                        phaseResult.errorCount(), phaseResult.sentMessages() / (double) scenario.measureSeconds(),
                        resourceMetrics.averageCpuLoad(), resourceMetrics.averageThreadCount(),
                        ReliableMessageLatencyMetrics.fromNanos(runtime.messageTracker().latenciesNanos()));
                if (!completed && phaseResult.sentMessages() > 0 && !result.stable()) {
                    System.err.println(runtime.buildDiagnostics(phaseResult.sentMessages()));
                }
                ReliableMessageBenchmarkReportFiles reportFiles = new ReliableMessageBenchmarkReportWriter()
                    .write(result, outputDirectory, runtime.objectMapper());
                runtime.messageTracker().clear();
                return new ReliableMessageBenchmarkExecution(result, reportFiles);
            }
        }
    }

    private PhaseResult executePhase(ReliableMessageGateway gateway, ReliableMessageBenchmarkScenario scenario,
            boolean countResult, String runId) throws Exception {
        ExecutorService senderExecutor = Executors.newFixedThreadPool(scenario.senderThreads(), runnable -> {
            Thread thread = new Thread(runnable, "reliable-message-benchmark-sender");
            thread.setDaemon(true);
            return thread;
        });
        AtomicLong sentMessages = new AtomicLong();
        AtomicLong errorCount = new AtomicLong();
        AtomicLong sequence = new AtomicLong();
        CountDownLatch readyLatch = new CountDownLatch(scenario.senderThreads());
        CountDownLatch startLatch = new CountDownLatch(1);
        Instant deadline = Instant.now()
            .plusSeconds(countResult ? scenario.measureSeconds() : scenario.warmupSeconds());
        String content = "x".repeat(Math.max(0, scenario.messageSize() - 64));
        for (int index = 0; index < scenario.senderThreads(); index++) {
            senderExecutor.submit(() -> {
                readyLatch.countDown();
                awaitLatch(startLatch);
                while (Instant.now().isBefore(deadline)) {
                    long current = sequence.incrementAndGet();
                    BenchmarkMessagePayload payload = new BenchmarkMessagePayload(runId, current, System.nanoTime(),
                            content);
                    String messageKey = runId + "-partition-" + (current % Math.max(1, scenario.topicPartitions()))
                            + "-" + current;
                    ReliableMessage<BenchmarkMessagePayload> message = new ReliableMessage<>();
                    message.setTopic(DestinationResolver.topicFor(scenario.provider()));
                    message.setType("BENCHMARK");
                    message.setSubtype("DEFAULT");
                    message.setBody(new ReliableMessageBody<>(messageKey, payload));
                    message.setHeader(
                            new ReliableMessageHeader(null, null, "reliable-message-benchmark", null, Instant.now()));
                    try {
                        ReliableMessageSendResult sendResult = gateway.sendSync(message);
                        if (countResult && sendResult.success()) {
                            sentMessages.incrementAndGet();
                        }
                        else if (countResult) {
                            errorCount.incrementAndGet();
                        }
                    }
                    catch (Exception exception) {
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
        senderExecutor.awaitTermination(
                (countResult ? scenario.measureSeconds() : scenario.warmupSeconds()) + scenario.awaitSeconds(),
                TimeUnit.SECONDS);
        return new PhaseResult(sentMessages.get(), errorCount.get());
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private record PhaseResult(long sentMessages, long errorCount) {
    }

    private interface ProviderRuntime extends AutoCloseable {

        static ProviderRuntime start(ReliableMessageBenchmarkScenario scenario) {
            return switch (scenario.provider()) {
                case KAFKA -> new KafkaRuntime(scenario).start();
                case PULSAR -> new PulsarRuntime(scenario).start();
                case RABBITMQ -> new RabbitmqRuntime(scenario).start();
                case ROCKETMQ -> new RocketmqRuntime(scenario).start();
            };
        }

        void awaitConsumerReady();

        ReliableMessageGateway gateway();

        BenchmarkMessageTracker messageTracker();

        ObjectMapper objectMapper();

        String buildDiagnostics(long expectedMessages);

    }

    private abstract static class AbstractRuntime implements ProviderRuntime {

        protected static final DockerImageName MONGODB_IMAGE = DockerImageName.parse("mongo:7.0");

        protected final ReliableMessageBenchmarkScenario scenario;

        protected final MongoDBContainer mongo = new MongoDBContainer(MONGODB_IMAGE)
            .withStartupTimeout(Duration.ofSeconds(60));

        protected ConfigurableApplicationContext context;

        private AbstractRuntime(ReliableMessageBenchmarkScenario scenario) {
            this.scenario = scenario;
        }

        protected abstract void startInfra();

        protected abstract void stopInfra();

        protected abstract void enrichProperties(Map<String, Object> properties);

        protected ProviderRuntime start() {
            startInfra();
            mongo.start();
            Map<String, Object> properties = commonProperties();
            enrichProperties(properties);
            context = new SpringApplicationBuilder(ReliableMessageBenchmarkApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties)
                .run();
            return this;
        }

        protected Map<String, Object> commonProperties() {
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("spring.data.mongodb.uri",
                    mongo.getReplicaSetUrl("reliable_message_benchmark_" + System.currentTimeMillis()));
            properties.put("spring.autoconfigure.exclude", excludes());
            properties.put("quick.reliable-message.enabled", "true");
            properties.put("quick.reliable-message.source-system", "reliable-message-benchmark");
            properties.put("quick.reliable-message.consumer.auto-startup", "true");
            properties.put("quick.reliable-message.consumer.business-executor-threads",
                    String.valueOf(scenario.businessThreads()));
            properties.put("quick.reliable-message.consumer.default-timeout", "30s");
            properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
            properties.put("quick.reliable-message.consumer.batch-commit-size",
                    String.valueOf(scenario.batchCommitSize()));
            // 当前 benchmark 只度量发送、消费、存储与确认主链路，
            // 不把补偿扫描和分布式锁开销混进基线结果；如需测补偿，需要单独扩展场景与依赖。
            properties.put("quick.reliable-message.compensation.enabled", "false");
            properties.put("quick.reliable-message.benchmark.topic", DestinationResolver.topicFor(scenario.provider()));
            properties.put("quick.reliable-message.benchmark.group", DestinationResolver.groupFor(scenario.provider()));
            properties.put("quick.reliable-message.benchmark.listener-concurrency",
                    String.valueOf(scenario.listenerConcurrency()));
            properties.put("logging.level.root", "WARN");
            properties.put("logging.level.org.dw.reliablemessage", "WARN");
            return properties;
        }

        private String excludes() {
            String common = "org.redisson.spring.starter.RedissonAutoConfigurationV2";
            return switch (scenario.provider()) {
                case KAFKA -> common
                        + ",org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration,org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration,org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration";
                case PULSAR -> common
                        + ",org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration,org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration,org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration";
                case RABBITMQ -> common
                        + ",org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration,org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration,org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration";
                case ROCKETMQ -> common
                        + ",org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration,org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration,org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration";
            };
        }

        @Override
        public void awaitConsumerReady() {
            ReliableMessageConsumerLifecycle lifecycle = context.getBean(ReliableMessageConsumerLifecycle.class);
            long deadline = System.currentTimeMillis() + 10_000L;
            while (System.currentTimeMillis() < deadline) {
                if (lifecycle.isRunning()) {
                    sleepSilently(2_000L);
                    return;
                }
                sleepSilently(100L);
            }
            throw new IllegalStateException("benchmark consumer 未在超时时间内进入 running 状态");
        }

        @Override
        public ReliableMessageGateway gateway() {
            return context.getBean(ReliableMessageGateway.class);
        }

        @Override
        public BenchmarkMessageTracker messageTracker() {
            return context.getBean(BenchmarkMessageTracker.class);
        }

        @Override
        public ObjectMapper objectMapper() {
            return context.getBean(ObjectMapper.class);
        }

        @Override
        public String buildDiagnostics(long expectedMessages) {
            MongoTemplate mongoTemplate = context.getBean(MongoTemplate.class);
            ReliableMessageListenerRegistrar listenerRegistrar = context
                .getBean(ReliableMessageListenerRegistrar.class);
            ReliableMessageConsumerLifecycle lifecycle = context.getBean(ReliableMessageConsumerLifecycle.class);
            String binderProvider = context.getBeanProvider(MessageTransportConsumerBinder.class)
                .getIfAvailable(() -> null) == null ? "none"
                        : context.getBean(MessageTransportConsumerBinder.class).provider();
            return "provider=" + scenario.provider().id() + ", expectedMessages=" + expectedMessages
                    + ", handledMessages=" + messageTracker().handledMessages() + ", lifecycleRunning="
                    + lifecycle.isRunning() + ", listenerCount="
                    + listenerRegistrar.getListenerRegistry().listeners().size() + ", listenerDefinitions="
                    + listenerRegistrar.getListenerRegistry()
                        .listeners()
                        .stream()
                        .map(listener -> listener.definition().getId() + "[topic=" + listener.definition().getTopic()
                                + ", group=" + listener.definition().getGroup() + ", concurrency="
                                + listener.definition().getConcurrency() + "]")
                        .toList()
                    + ", binderProvider=" + binderProvider + ", consumerWorkLogCount="
                    + countCollection(mongoTemplate,
                            org.dw.reliablemessage.core.support.ReliableMessageCollections.CONSUMER_WORK_LOG)
                    + ", providerDiagnostics=" + providerDiagnostics();
        }

        protected String providerDiagnostics() {
            return "n/a";
        }

        protected long countCollection(MongoTemplate mongoTemplate, String collectionName) {
            return mongoTemplate.collectionExists(collectionName)
                    ? mongoTemplate.getCollection(collectionName).countDocuments() : 0L;
        }

        @Override
        public void close() {
            if (context != null) {
                context.close();
            }
            mongo.stop();
            stopInfra();
        }

    }

    private static final class KafkaRuntime extends AbstractRuntime {

        private static final DockerImageName KAFKA_IMAGE = DockerImageName.parse("confluentinc/cp-kafka:7.6.1");

        private static final String BENCHMARK_TOPIC = "reliable-message-benchmark";

        private KafkaContainer kafka;

        private KafkaRuntime(ReliableMessageBenchmarkScenario scenario) {
            super(scenario);
        }

        @Override
        protected void startInfra() {
            kafka = new KafkaContainer(KAFKA_IMAGE).withStartupTimeout(Duration.ofSeconds(60));
            kafka.start();
            try (AdminClient admin = AdminClient
                .create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
                admin.createTopics(List.of(new NewTopic(BENCHMARK_TOPIC, scenario.topicPartitions(), (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
            }
            catch (Exception exception) {
                String message = exception.getMessage();
                if (message == null || !message.contains("TopicExistsException")) {
                    throw new IllegalStateException("预创建 benchmark topic 失败", exception);
                }
            }
        }

        @Override
        protected void stopInfra() {
            kafka.stop();
        }

        @Override
        protected void enrichProperties(Map<String, Object> properties) {
            properties.put("spring.kafka.bootstrap-servers", kafka.getBootstrapServers());
            properties.put("spring.kafka.consumer.auto-offset-reset", "earliest");
            properties.put("spring.kafka.consumer.key-deserializer",
                    "org.apache.kafka.common.serialization.StringDeserializer");
            properties.put("spring.kafka.consumer.value-deserializer",
                    "org.apache.kafka.common.serialization.StringDeserializer");
            properties.put("spring.kafka.producer.key-serializer",
                    "org.apache.kafka.common.serialization.StringSerializer");
            properties.put("spring.kafka.producer.value-serializer",
                    "org.apache.kafka.common.serialization.StringSerializer");
        }

    }

    private static final class PulsarRuntime extends AbstractRuntime {

        private static final DockerImageName PULSAR_IMAGE = DockerImageName.parse("apachepulsar/pulsar:3.3.7");

        private GenericContainer<?> pulsar;

        private PulsarRuntime(ReliableMessageBenchmarkScenario scenario) {
            super(scenario);
        }

        @Override
        protected void startInfra() {
            pulsar = new GenericContainer<>(PULSAR_IMAGE).withExposedPorts(6650, 8080)
                .withCommand("bin/pulsar", "standalone")
                .withStartupTimeout(Duration.ofSeconds(90));
            pulsar.start();
            createPartitionedTopicWithRetry();
        }

        @Override
        protected void stopInfra() {
            pulsar.stop();
        }

        @Override
        protected void enrichProperties(Map<String, Object> properties) {
            properties.put("spring.pulsar.client.service-url",
                    "pulsar://" + pulsar.getHost() + ":" + pulsar.getMappedPort(6650));
            properties.put("spring.pulsar.admin.service-url",
                    "http://" + pulsar.getHost() + ":" + pulsar.getMappedPort(8080));
        }

        @Override
        protected String providerDiagnostics() {
            return "pulsarTopic=" + DestinationResolver.PULSAR_TOPIC;
        }

        private void createPartitionedTopicWithRetry() {
            IllegalStateException lastFailure = null;
            for (int attempt = 1; attempt <= 5; attempt++) {
                try {
                    Container.ExecResult result = pulsar.execInContainer("bin/pulsar-admin", "topics",
                            "create-partitioned-topic", DestinationResolver.PULSAR_TOPIC, "--partitions",
                            String.valueOf(scenario.topicPartitions()));
                    if (result.getExitCode() == 0 || result.getStdout().contains("Partitioned topic already exists")
                            || result.getStderr().contains("Partitioned topic already exists")) {
                        return;
                    }
                    lastFailure = new IllegalStateException("创建 Pulsar partitioned topic 失败，stdout="
                            + result.getStdout() + ", stderr=" + result.getStderr());
                }
                catch (Exception exception) {
                    lastFailure = new IllegalStateException("执行 Pulsar topic 初始化命令失败", exception);
                }
                sleepSilently(1_000L);
            }
            throw lastFailure == null ? new IllegalStateException("创建 Pulsar partitioned topic 失败") : lastFailure;
        }

    }

    private static final class RabbitmqRuntime extends AbstractRuntime {

        private static final DockerImageName RABBIT_IMAGE = DockerImageName.parse("rabbitmq:4.0-management");

        private GenericContainer<?> rabbit;

        private RabbitmqRuntime(ReliableMessageBenchmarkScenario scenario) {
            super(scenario);
        }

        @Override
        protected void startInfra() {
            rabbit = new GenericContainer<>(RABBIT_IMAGE).withExposedPorts(5672)
                .withStartupTimeout(Duration.ofSeconds(60));
            rabbit.start();
        }

        @Override
        protected void stopInfra() {
            rabbit.stop();
        }

        @Override
        protected void enrichProperties(Map<String, Object> properties) {
            properties.put("spring.rabbitmq.host", rabbit.getHost());
            properties.put("spring.rabbitmq.port", rabbit.getMappedPort(5672));
            properties.put("spring.rabbitmq.username", "guest");
            properties.put("spring.rabbitmq.password", "guest");
        }

        @Override
        protected String providerDiagnostics() {
            try {
                RabbitTemplate rabbitTemplate = context.getBean(RabbitTemplate.class);
                Integer count = rabbitTemplate.execute(
                        channel -> channel.queueDeclarePassive(DestinationResolver.RABBIT_QUEUE).getMessageCount());
                return "rabbitmqQueueDepth=" + count;
            }
            catch (Exception exception) {
                return "rabbitmqQueueDepth=unavailable";
            }
        }

    }

    private static final class RocketmqRuntime extends AbstractRuntime {

        private static final DockerImageName ROCKETMQ_IMAGE = DockerImageName.parse("apache/rocketmq:5.3.3");

        private final Network network = Network.newNetwork();

        private GenericContainer<?> namesrv;

        private GenericContainer<?> broker;

        private int namesrvPort;

        private int brokerPort;

        private RocketmqRuntime(ReliableMessageBenchmarkScenario scenario) {
            super(scenario);
        }

        @Override
        protected void startInfra() {
            namesrvPort = findAvailablePort();
            brokerPort = findAvailablePort();
            namesrv = new GenericContainer<>(ROCKETMQ_IMAGE).withNetwork(network)
                .withNetworkAliases("rmqnamesrv")
                .withExposedPorts(9876)
                .withCreateContainerCmdModifier(cmd -> cmd.withHostConfig(hostConfig(cmd.getHostConfig())
                    .withPortBindings(new PortBinding(Ports.Binding.bindPort(namesrvPort), new ExposedPort(9876)))))
                .withCommand("sh", "mqnamesrv")
                .withStartupTimeout(Duration.ofSeconds(90));
            broker = new GenericContainer<>(ROCKETMQ_IMAGE).withNetwork(network)
                .withExposedPorts(brokerPort)
                .withCreateContainerCmdModifier(
                        cmd -> cmd.withHostConfig(hostConfig(cmd.getHostConfig()).withPortBindings(
                                new PortBinding(Ports.Binding.bindPort(brokerPort), new ExposedPort(brokerPort)))))
                .withCopyToContainer(Transferable.of(brokerConf(brokerPort)),
                        "/home/rocketmq/rocketmq-5.3.3/conf/broker.conf")
                .withCommand("sh", "mqbroker", "-n", "rmqnamesrv:9876", "-c",
                        "/home/rocketmq/rocketmq-5.3.3/conf/broker.conf")
                .withStartupTimeout(Duration.ofSeconds(120));
            namesrv.start();
            broker.start();
            DefaultMQProducer producer = new DefaultMQProducer("reliable-message-benchmark-admin");
            producer.setNamesrvAddr("127.0.0.1:" + namesrvPort);
            try {
                producer.start();
                producer.createTopic("TBW102", DestinationResolver.ROCKET_TOPIC, scenario.topicPartitions(), Map.of());
            }
            catch (Exception ignored) {
            }
            finally {
                producer.shutdown();
            }
        }

        @Override
        protected void stopInfra() {
            broker.stop();
            namesrv.stop();
            network.close();
        }

        @Override
        protected void enrichProperties(Map<String, Object> properties) {
            properties.put("rocketmq.name-server", "127.0.0.1:" + namesrvPort);
            properties.put("rocketmq.producer.group", "reliable-message-benchmark-producer-group");
        }

        @Override
        protected String providerDiagnostics() {
            return "rocketmqTopic=" + DestinationResolver.ROCKET_TOPIC + ", topicStatus="
                    + execRocketmqAdmin("topicStatus", "-t", DestinationResolver.ROCKET_TOPIC) + ", consumerProgress="
                    + execRocketmqAdmin("consumerProgress", "-g", DestinationResolver.groupFor(scenario.provider()));
        }

        private String execRocketmqAdmin(String command, String... args) {
            if (broker == null || !broker.isRunning()) {
                return command + "=broker-not-running";
            }
            List<String> commandLine = new ArrayList<>();
            commandLine.add("sh");
            commandLine.add("mqadmin");
            commandLine.add(command);
            commandLine.add("-n");
            commandLine.add("rmqnamesrv:9876");
            commandLine.addAll(List.of(args));
            try {
                Container.ExecResult result = broker.execInContainer(commandLine.toArray(String[]::new));
                return command + "(exit=" + result.getExitCode() + ", stdout=" + compact(result.getStdout())
                        + ", stderr=" + compact(result.getStderr()) + ")";
            }
            catch (Exception exception) {
                return command + "=unavailable(" + exception.getClass().getSimpleName() + ":" + exception.getMessage()
                        + ")";
            }
        }

    }

    private static final class DestinationResolver {

        private static final String KAFKA_TOPIC = "reliable-message-benchmark";

        private static final String PULSAR_TOPIC = "persistent://public/default/reliable-message-benchmark";

        private static final String RABBIT_EXCHANGE = "reliable-message-benchmark.exchange";

        private static final String RABBIT_QUEUE = "reliable-message-benchmark.queue";

        private static final String RABBIT_ROUTING_KEY = "benchmark.message";

        private static final String ROCKET_TOPIC = "reliable-message-benchmark";

        private DestinationResolver() {
        }

        private static String topicFor(ReliableMessageBenchmarkProvider provider) {
            return switch (provider) {
                case KAFKA -> KAFKA_TOPIC;
                case PULSAR -> PULSAR_TOPIC;
                case RABBITMQ ->
                    new RabbitmqDestination(RABBIT_EXCHANGE, RABBIT_ROUTING_KEY, RABBIT_QUEUE, RABBIT_ROUTING_KEY)
                        .toTopic();
                case ROCKETMQ -> new RocketmqDestination(ROCKET_TOPIC, "benchmark", "").toTopic();
            };
        }

        private static String groupFor(ReliableMessageBenchmarkProvider provider) {
            return switch (provider) {
                case KAFKA -> KAFKA_TOPIC + "-group";
                case PULSAR -> "reliable-message-benchmark-sub";
                case RABBITMQ -> RABBIT_QUEUE;
                case ROCKETMQ -> "reliable-message-benchmark-group";
            };
        }

    }

    private static HostConfig hostConfig(HostConfig config) {
        return config == null ? new HostConfig() : config;
    }

    private static String brokerConf(int brokerPort) {
        return """
                brokerClusterName=DefaultCluster
                brokerName=benchmark-broker
                brokerId=0
                brokerRole=ASYNC_MASTER
                flushDiskType=ASYNC_FLUSH
                autoCreateTopicEnable=true
                listenPort=%d
                brokerIP1=127.0.0.1
                """.formatted(brokerPort);
    }

    private static int findAvailablePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
        catch (Exception exception) {
            throw new IllegalStateException("无法分配可用端口", exception);
        }
    }

    private static String compact(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String compacted = text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').replaceAll("\\s+", " ").trim();
        return compacted.length() > 1_000 ? compacted.substring(0, 1_000) + "..." : compacted;
    }

    private static void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

}
