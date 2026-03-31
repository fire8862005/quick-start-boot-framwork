package org.dw.reliablemessage.sample.rocketmq.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.sun.net.httpserver.HttpServer;

import org.dw.reliablemessage.sample.rocketmq.producer.ReliableMessageRocketmqProducerSampleApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * RocketMQ sample 对 sample 端到端测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class RocketmqReliableMessageSamplesEndToEndTest {

    private static final int NAMESRV_HOST_PORT = 19876;
    private static final int BROKER_HOST_PORT = 19111;
    private static final Network NETWORK = Network.newNetwork();
    private static final String BROKER_CONF = """
            brokerClusterName=DefaultCluster
            brokerName=broker-a
            brokerId=0
            deleteWhen=04
            fileReservedTime=48
            brokerRole=ASYNC_MASTER
            flushDiskType=ASYNC_FLUSH
            autoCreateTopicEnable=true
            listenPort=19111
            brokerIP1=127.0.0.1
            """;

    private static final GenericContainer<?> NAMESRV = new GenericContainer<>(DockerImageName.parse("apache/rocketmq:5.3.3"))
            .withNetwork(NETWORK)
            .withNetworkAliases("rmqnamesrv")
            .withExposedPorts(9876)
            .withCreateContainerCmdModifier(cmd -> cmd.withHostConfig(resolveHostConfig(cmd.getHostConfig())
                    .withPortBindings(new PortBinding(Ports.Binding.bindPort(NAMESRV_HOST_PORT), new ExposedPort(9876)))))
            .withCommand("sh", "mqnamesrv")
            .withStartupTimeout(Duration.ofSeconds(90));
    private static final GenericContainer<?> BROKER = new GenericContainer<>(DockerImageName.parse("apache/rocketmq:5.3.3"))
            .withNetwork(NETWORK)
            .withExposedPorts(BROKER_HOST_PORT)
            .withCreateContainerCmdModifier(cmd -> cmd.withHostConfig(resolveHostConfig(cmd.getHostConfig())
                    .withPortBindings(new PortBinding(Ports.Binding.bindPort(BROKER_HOST_PORT), new ExposedPort(BROKER_HOST_PORT)))))
            .withCopyToContainer(Transferable.of(BROKER_CONF), "/home/rocketmq/rocketmq-5.3.3/conf/broker.conf")
            .withCommand("sh", "mqbroker", "-n", "rmqnamesrv:9876", "-c", "/home/rocketmq/rocketmq-5.3.3/conf/broker.conf")
            .withStartupTimeout(Duration.ofSeconds(120));
    private static final MongoDBContainer MONGODB = new MongoDBContainer(DockerImageName.parse("mongo:7.0"))
            .withStartupTimeout(Duration.ofSeconds(60));

    @Test
    void shouldDeliverMessagesFromProducerSampleToConsumerSample() throws Exception {
        ensureContainersStarted();
        try (OtlpCaptureServer otlpCaptureServer = new OtlpCaptureServer();
             ConfigurableApplicationContext consumerContext = startConsumerSample(otlpCaptureServer);
             ConfigurableApplicationContext producerContext = startProducerSample(otlpCaptureServer)) {
            HttpClient httpClient = HttpClient.newHttpClient();
            ObjectMapper objectMapper = producerContext.getBean(ObjectMapper.class);
            int producerPort = localPort(producerContext);
            int consumerPort = localPort(consumerContext);
            String producerBaseUrl = "http://127.0.0.1:" + producerPort + "/reliable-message/sample/rocketmq/producer";
            String consumerBaseUrl = "http://127.0.0.1:" + consumerPort + "/reliable-message/sample/rocketmq/consumer";

            awaitHealth(httpClient, producerBaseUrl + "/health", Duration.ofSeconds(20));
            awaitHealth(httpClient, consumerBaseUrl + "/health", Duration.ofSeconds(20));

            JsonNode syncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/order-paid",
                    Map.of("orderNo", "ORD-Q-1", "content", "order-paid"));
            JsonNode asyncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-sync",
                    Map.of("orderNo", "ORD-Q-2", "content", "inventory-sync"));
            JsonNode asyncSubscriptionResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-notify",
                    Map.of("orderNo", "ORD-Q-3", "content", "inventory-notify"));
            JsonNode expertResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid",
                    Map.of("orderNo", "ORD-Q-4", "content", "expert-order-paid"));
            JsonNode groupedResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid-group",
                    Map.of("orderNo", "ORD-Q-5", "content", "expert-group"));

            assertThat(syncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncSubscriptionResult.path("success").asBoolean()).isTrue();
            assertThat(expertResult.path("success").asBoolean()).isTrue();
            assertThat(groupedResult.path("success").asBoolean()).isTrue();

            JsonNode consumerHealth = awaitEvents(httpClient, objectMapper, consumerBaseUrl + "/health", 5, Duration.ofSeconds(35));
            assertThat(extractEvents(consumerHealth))
                    .contains(
                            "annotated:ORD-Q-1:order-paid",
                            "handler:ORD-Q-2:inventory-sync",
                            "handler-subscription:ORD-Q-3:inventory-notify",
                            "annotated:ORD-Q-4:expert-order-paid",
                            "annotated:ORD-Q-5:expert-group"
                    );
            assertThat(getText(httpClient, "http://127.0.0.1:" + producerPort + "/actuator/prometheus"))
                    .contains("quick_reliable_message");
            assertThat(sumMeasurements(getJson(httpClient, objectMapper,
                    "http://127.0.0.1:" + producerPort + "/actuator/metrics/quick.reliable.message.send.total")))
                    .isGreaterThan(0.0D);
            assertThat(sumMeasurements(getJson(httpClient, objectMapper,
                    "http://127.0.0.1:" + consumerPort + "/actuator/metrics/quick.reliable.message.consume.total")))
                    .isGreaterThan(0.0D);
            otlpCaptureServer.awaitRequests(1, Duration.ofSeconds(20));
            assertThat(otlpCaptureServer.requests())
                    .anySatisfy(request -> {
                        assertThat(request.method()).isEqualTo("POST");
                        assertThat(request.path()).isEqualTo("/v1/traces");
                        assertThat(request.bodyLength()).isGreaterThan(0);
                    });
        }
    }

    private static HostConfig resolveHostConfig(HostConfig current) {
        return current == null ? new HostConfig() : current;
    }

    private void ensureContainersStarted() {
        if (!NAMESRV.isRunning()) {
            NAMESRV.start();
        }
        if (!BROKER.isRunning()) {
            BROKER.start();
        }
        if (!MONGODB.isRunning()) {
            MONGODB.start();
        }
    }

    private ConfigurableApplicationContext startProducerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessageRocketmqProducerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(producerProperties("rocketmq-producer-sample-test", otlpCaptureServer)));
    }

    private ConfigurableApplicationContext startConsumerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessageRocketmqConsumerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(sharedProperties("rocketmq-consumer-sample-test", otlpCaptureServer)));
    }

    private Map<String, Object> sharedProperties(String sourceSystem, OtlpCaptureServer otlpCaptureServer) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("rocketmq.name-server", "127.0.0.1:" + NAMESRV_HOST_PORT);
        properties.put("rocketmq.producer.group", "reliable-message-rocketmq-producer-sample-group");
        properties.put("spring.data.mongodb.uri", MONGODB.getReplicaSetUrl("reliable_message_rocketmq_sample_test"));
        properties.put("server.port", "0");
        properties.put("quick.reliable-message.enabled", "true");
        properties.put("quick.reliable-message.source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-subtype", "DEFAULT");
        properties.put("quick.reliable-message.producer.default-sync-timeout", "15s");
        properties.put("quick.reliable-message.publishers.orderPaid.type", "ORDER_PAID");
        properties.put("quick.reliable-message.publishers.inventorySync.type", "INVENTORY_SYNC");
        properties.put("quick.reliable-message.publishers.inventoryNotify.type", "INVENTORY_NOTIFY");
        properties.put("quick.reliable-message.rocketmq.bindings.orderPaid.topic", "reliable-message-demo-order-paid");
        properties.put("quick.reliable-message.rocketmq.bindings.orderPaid.tag", "order-paid");
        properties.put("quick.reliable-message.rocketmq.bindings.inventorySync.topic", "reliable-message-demo-inventory-sync");
        properties.put("quick.reliable-message.rocketmq.bindings.inventorySync.tag", "inventory-sync");
        properties.put("quick.reliable-message.rocketmq.bindings.inventoryNotify.topic", "reliable-message-demo-inventory-notify");
        properties.put("quick.reliable-message.rocketmq.bindings.inventoryNotify.tag", "inventory-notify");
        properties.put("quick.reliable-message.rocketmq.publishers.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.rocketmq.publishers.inventorySync.binding", "inventorySync");
        properties.put("quick.reliable-message.rocketmq.publishers.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.subscriptions.orderPaid.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.orderPaid.timeout", "15s");
        properties.put("quick.reliable-message.rocketmq.subscriptions.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.rocketmq.subscriptions.orderPaid.consumer-group", "reliable-message-demo-order-paid-group");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.timeout", "15s");
        properties.put("quick.reliable-message.rocketmq.subscriptions.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.rocketmq.subscriptions.inventoryNotify.consumer-group", "reliable-message-demo-inventory-notify-group");
        properties.put("quick.reliable-message.consumer.auto-startup", "true");
        properties.put("quick.reliable-message.consumer.default-timeout", "5s");
        properties.put("quick.reliable-message.consumer.batch-commit-size", "1");
        properties.put("quick.reliable-message.compensation.enabled", "false");
        properties.put("management.tracing.enabled", "true");
        properties.put("management.tracing.sampling.probability", "1.0");
        properties.put("management.otlp.tracing.export.enabled", "true");
        properties.put("management.otlp.tracing.endpoint", otlpCaptureServer.endpoint());
        properties.put("management.otlp.metrics.export.enabled", "false");
        properties.put("management.otlp.logging.export.enabled", "false");
        return properties;
    }

    private Map<String, Object> producerProperties(String sourceSystem, OtlpCaptureServer otlpCaptureServer) {
        Map<String, Object> properties = sharedProperties(sourceSystem, otlpCaptureServer);
        properties.put("quick.reliable-message.consumer.auto-startup", "false");
        return properties;
    }

    private String[] asCommandLineArguments(Map<String, Object> properties) {
        return properties.entrySet()
                .stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
                .toArray(String[]::new);
    }

    private int localPort(ConfigurableApplicationContext context) {
        Integer port = context.getEnvironment().getProperty("local.server.port", Integer.class);
        assertThat(port).isNotNull();
        return port;
    }

    private void awaitHealth(HttpClient httpClient, String url, Duration timeout) throws Exception {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            HttpResponse<String> response = httpClient.send(
                    HttpRequest.newBuilder(URI.create(url)).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() == 200) {
                return;
            }
            sleepSilently(100L);
        }
        throw new AssertionError("健康检查未在超时时间内返回 200: " + url);
    }

    private JsonNode postJson(HttpClient httpClient, ObjectMapper objectMapper, String url, Map<String, Object> body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return objectMapper.readTree(response.body());
    }

    private JsonNode getJson(HttpClient httpClient, ObjectMapper objectMapper, String url) throws Exception {
        HttpResponse<String> response = httpClient.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(response.statusCode()).isEqualTo(200);
        return objectMapper.readTree(response.body());
    }

    private String getText(HttpClient httpClient, String url) throws Exception {
        HttpResponse<String> response = httpClient.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private double sumMeasurements(JsonNode metricNode) {
        double total = 0.0D;
        for (JsonNode measurement : metricNode.path("measurements")) {
            total += measurement.path("value").asDouble(0.0D);
        }
        return total;
    }

    private JsonNode awaitEvents(HttpClient httpClient,
                                 ObjectMapper objectMapper,
                                 String url,
                                 int expectedSize,
                                 Duration timeout) throws Exception {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        JsonNode latest = objectMapper.createObjectNode();
        while (System.currentTimeMillis() < deadline) {
            HttpResponse<String> response = httpClient.send(
                    HttpRequest.newBuilder(URI.create(url)).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(response.statusCode()).isEqualTo(200);
            latest = objectMapper.readTree(response.body());
            if (latest.path("events").size() >= expectedSize) {
                return latest;
            }
            sleepSilently(100L);
        }
        assertThat(latest.path("events")).hasSize(expectedSize);
        return latest;
    }

    private List<String> extractEvents(JsonNode consumerHealth) {
        List<String> events = new ArrayList<>();
        consumerHealth.path("events").forEach(node -> events.add(node.asText()));
        return events;
    }

    private static void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class OtlpCaptureServer implements AutoCloseable {

        private final HttpServer httpServer;
        private final ExecutorService executorService;
        private final List<CapturedRequest> requests = new CopyOnWriteArrayList<>();

        private OtlpCaptureServer() throws IOException {
            this.httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            this.executorService = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "otlp-capture-server");
                thread.setDaemon(true);
                return thread;
            });
            this.httpServer.createContext("/v1/traces", exchange -> {
                byte[] body = exchange.getRequestBody().readAllBytes();
                requests.add(new CapturedRequest(
                        exchange.getRequestMethod(),
                        exchange.getRequestURI().getPath(),
                        exchange.getRequestHeaders().getFirst("Content-Type"),
                        body.length
                ));
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
            });
            this.httpServer.setExecutor(executorService);
            this.httpServer.start();
        }

        private String endpoint() {
            return "http://127.0.0.1:" + httpServer.getAddress().getPort() + "/v1/traces";
        }

        private List<CapturedRequest> requests() {
            return requests;
        }

        private void awaitRequests(int expectedSize, Duration timeout) {
            long deadline = System.currentTimeMillis() + timeout.toMillis();
            while (System.currentTimeMillis() < deadline) {
                if (requests.size() >= expectedSize) {
                    return;
                }
                sleepSilently(100L);
            }
            assertThat(requests.size()).isGreaterThanOrEqualTo(expectedSize);
        }

        @Override
        public void close() {
            httpServer.stop(0);
            executorService.shutdownNow();
        }

        private record CapturedRequest(
                String method,
                String path,
                String contentType,
                int bodyLength
        ) {
        }
    }
}
