package org.dw.reliablemessage.sample.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.dw.reliablemessage.sample.producer.ReliableMessagePulsarProducerSampleApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Pulsar sample 对 sample 端到端测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class PulsarReliableMessageSamplesEndToEndTest {

    private static final GenericContainer<?> PULSAR = new GenericContainer<>(DockerImageName.parse("apachepulsar/pulsar:3.3.7"))
            .withExposedPorts(6650, 8080)
            .withCommand("bin/pulsar standalone")
            .withStartupTimeout(Duration.ofSeconds(90));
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
            String producerBaseUrl = "http://127.0.0.1:" + producerPort + "/reliable-message/sample/pulsar/producer";
            String consumerBaseUrl = "http://127.0.0.1:" + consumerPort + "/reliable-message/sample/pulsar/consumer";

            awaitHealth(httpClient, producerBaseUrl + "/health", Duration.ofSeconds(15));
            awaitHealth(httpClient, consumerBaseUrl + "/health", Duration.ofSeconds(15));

            JsonNode syncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/order-paid",
                    Map.of("orderNo", "ORD-P-1", "content", "order-paid"));
            JsonNode asyncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-sync",
                    Map.of("orderNo", "ORD-P-2", "content", "inventory-sync"));
            JsonNode asyncSubscriptionResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-notify",
                    Map.of("orderNo", "ORD-P-3", "content", "inventory-notify"));
            JsonNode expertResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid",
                    Map.of("orderNo", "ORD-P-4", "content", "expert-order-paid"));
            JsonNode expertTimeoutResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid-timeout",
                    Map.of("orderNo", "ORD-P-5", "content", "expert-timeout"));

            assertThat(syncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncSubscriptionResult.path("success").asBoolean()).isTrue();
            assertThat(expertResult.path("success").asBoolean()).isTrue();
            assertThat(expertTimeoutResult.path("success").asBoolean()).isTrue();

            JsonNode consumerHealth = awaitEvents(httpClient, objectMapper, consumerBaseUrl + "/health", 5, Duration.ofSeconds(30));
            assertThat(extractEvents(consumerHealth))
                    .contains(
                            "annotated:ORD-P-1:order-paid",
                            "handler:ORD-P-2:inventory-sync",
                            "handler-subscription:ORD-P-3:inventory-notify",
                            "annotated:ORD-P-4:expert-order-paid",
                            "annotated:ORD-P-5:expert-timeout"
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

    private void ensureContainersStarted() {
        if (!PULSAR.isRunning()) {
            PULSAR.start();
        }
        if (!MONGODB.isRunning()) {
            MONGODB.start();
        }
    }

    private ConfigurableApplicationContext startProducerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessagePulsarProducerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(producerProperties("pulsar-producer-sample-test", otlpCaptureServer)));
    }

    private ConfigurableApplicationContext startConsumerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessagePulsarConsumerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(sharedProperties("pulsar-consumer-sample-test", otlpCaptureServer)));
    }

    private Map<String, Object> sharedProperties(String sourceSystem, OtlpCaptureServer otlpCaptureServer) {
        Map<String, Object> properties = new LinkedHashMap<>();
        String pulsarServiceUrl = "pulsar://" + PULSAR.getHost() + ":" + PULSAR.getMappedPort(6650);
        properties.put("sample.pulsar.service-url", pulsarServiceUrl);
        properties.put("sample.pulsar.admin-service-url", "http://" + PULSAR.getHost() + ":" + PULSAR.getMappedPort(8080));
        properties.put("spring.data.mongodb.uri", MONGODB.getReplicaSetUrl("reliable_message_pulsar_sample_test"));
        properties.put("server.port", "0");
        properties.put("quick.reliable-message.enabled", "true");
        properties.put("quick.reliable-message.source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-subtype", "DEFAULT");
        properties.put("quick.reliable-message.producer.default-sync-timeout", "15s");
        properties.put("quick.reliable-message.publishers.orderPaid.type", "ORDER_PAID");
        properties.put("quick.reliable-message.publishers.inventorySync.type", "INVENTORY_SYNC");
        properties.put("quick.reliable-message.publishers.inventoryNotify.type", "INVENTORY_NOTIFY");
        properties.put("quick.reliable-message.pulsar.bindings.orderPaid.tenant", "public");
        properties.put("quick.reliable-message.pulsar.bindings.orderPaid.namespace", "default");
        properties.put("quick.reliable-message.pulsar.bindings.orderPaid.topic", "demo-order-paid");
        properties.put("quick.reliable-message.pulsar.bindings.inventorySync.tenant", "public");
        properties.put("quick.reliable-message.pulsar.bindings.inventorySync.namespace", "default");
        properties.put("quick.reliable-message.pulsar.bindings.inventorySync.topic", "demo-inventory-sync");
        properties.put("quick.reliable-message.pulsar.bindings.inventoryNotify.tenant", "public");
        properties.put("quick.reliable-message.pulsar.bindings.inventoryNotify.namespace", "default");
        properties.put("quick.reliable-message.pulsar.bindings.inventoryNotify.topic", "demo-inventory-notify");
        properties.put("quick.reliable-message.pulsar.publishers.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.pulsar.publishers.inventorySync.binding", "inventorySync");
        properties.put("quick.reliable-message.pulsar.publishers.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.subscriptions.orderPaid.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.orderPaid.timeout", "15s");
        properties.put("quick.reliable-message.pulsar.subscriptions.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.pulsar.subscriptions.orderPaid.subscription-name", "order-paid-sub");
        properties.put("quick.reliable-message.pulsar.subscriptions.orderPaid.subscription-type", "SHARED");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.timeout", "15s");
        properties.put("quick.reliable-message.pulsar.subscriptions.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.pulsar.subscriptions.inventoryNotify.subscription-name", "inventory-notify-sub");
        properties.put("quick.reliable-message.pulsar.subscriptions.inventoryNotify.subscription-type", "SHARED");
        properties.put("quick.reliable-message.consumer.auto-startup", "true");
        properties.put("quick.reliable-message.consumer.default-timeout", "5s");
        properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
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
        // 端到端测试会在 consumer sample 的测试类路径里顺手拉起 producer sample，
        // 这里显式关闭自动启动消费，避免 producer-only 应用被测试类路径里的 consumer starter 误触发。
        properties.put("quick.reliable-message.consumer.auto-startup", "false");
        return properties;
    }

    /**
     * sample 默认配置里固定了演示端口和若干本地地址，测试期必须以命令行参数覆盖，
     * 才能确保 Testcontainers 地址、随机端口和 OTLP 捕获地址真正生效。
     *
     * @param properties 测试期覆盖属性
     * @return Spring Boot 命令行参数
     */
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

    private void sleepSilently(long millis) {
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
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                    return;
                }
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
