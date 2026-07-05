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

import org.dw.reliablemessage.sample.producer.ReliableMessageProducerSampleApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * sample 对 sample 端到端测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class ReliableMessageSamplesEndToEndTest {

    private static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"))
            .withStartupTimeout(Duration.ofSeconds(60));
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
            String producerBaseUrl = "http://127.0.0.1:" + producerPort + "/reliable-message/sample/producer";
            String consumerBaseUrl = "http://127.0.0.1:" + consumerPort + "/reliable-message/sample/consumer";

            awaitHealth(httpClient, producerBaseUrl + "/health", Duration.ofSeconds(10));
            awaitHealth(httpClient, consumerBaseUrl + "/health", Duration.ofSeconds(10));

            JsonNode syncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/order-paid",
                    Map.of("orderNo", "ORD-S-1", "content", "order-paid"));
            JsonNode asyncResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-sync",
                    Map.of("orderNo", "ORD-S-2", "content", "inventory-sync"));
            JsonNode asyncSubscriptionResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/inventory-notify",
                    Map.of("orderNo", "ORD-S-3", "content", "inventory-notify"));
            JsonNode expertResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid",
                    Map.of("orderNo", "ORD-S-4", "content", "expert-order-paid"));
            JsonNode expertTimeoutResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/expert/order-paid-timeout",
                    Map.of("orderNo", "ORD-S-5", "content", "expert-timeout"));
            JsonNode retryThenParkResult = postJson(httpClient, objectMapper, producerBaseUrl + "/send/retry-then-park",
                    Map.of("orderNo", "ORD-S-6", "content", "force-listener-failure"));

            assertThat(syncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncSubscriptionResult.path("success").asBoolean()).isTrue();
            assertThat(expertResult.path("success").asBoolean()).isTrue();
            assertThat(expertTimeoutResult.path("success").asBoolean()).isTrue();
            assertThat(retryThenParkResult.path("success").asBoolean()).isTrue();

            JsonNode consumerHealth = awaitEvents(httpClient, objectMapper, consumerBaseUrl + "/health", 8, Duration.ofSeconds(30));
            assertThat(extractEvents(consumerHealth))
                    .contains(
                            "annotated:ORD-S-1:order-paid",
                            "handler:ORD-S-2:inventory-sync",
                            "handler-subscription:ORD-S-3:inventory-notify",
                            "annotated:ORD-S-4:expert-order-paid",
                            "annotated:ORD-S-5:expert-timeout",
                            "retry-then-park-attempt:ORD-S-6:1:force-listener-failure",
                            "retry-then-park-attempt:ORD-S-6:2:force-listener-failure",
                            "retry-then-park-attempt:ORD-S-6:3:force-listener-failure"
                    );
            assertThat(getJson(httpClient, objectMapper, "http://127.0.0.1:" + consumerPort + "/actuator/health")
                    .path("components")
                    .has("reliableMessage"))
                    .isTrue();
            assertThat(getJson(httpClient, objectMapper, "http://127.0.0.1:" + consumerPort + "/actuator/reliableMessageOps")
                    .path("status")
                    .asText())
                    .isEqualTo("ok");
            JsonNode parkedRecords = awaitParkedRecords(httpClient, objectMapper,
                    "http://127.0.0.1:" + consumerPort + "/actuator/reliableMessageOps/parked?status=PARKED&limit=10",
                    "reliable-message-demo-retry-then-park-group",
                    Duration.ofSeconds(20));
            assertThat(parkedRecords.path("items"))
                    .anySatisfy(item -> {
                        assertThat(item.path("groupId").asText()).isEqualTo("reliable-message-demo-retry-then-park-group");
                        assertThat(item.path("listenerId").asText()).contains("retryThenPark");
                        assertThat(item.path("status").asText()).isEqualTo("PARKED");
                    });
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
        if (!KAFKA.isRunning()) {
            KAFKA.start();
        }
        if (!MONGODB.isRunning()) {
            MONGODB.start();
        }
    }

    private ConfigurableApplicationContext startProducerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessageProducerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(producerProperties("producer-sample-test", otlpCaptureServer)));
    }

    private ConfigurableApplicationContext startConsumerSample(OtlpCaptureServer otlpCaptureServer) {
        return new SpringApplicationBuilder(ReliableMessageConsumerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(asCommandLineArguments(sharedProperties("consumer-sample-test", otlpCaptureServer)));
    }

    private Map<String, Object> sharedProperties(String sourceSystem, OtlpCaptureServer otlpCaptureServer) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("spring.kafka.bootstrap-servers", KAFKA.getBootstrapServers());
        properties.put("spring.kafka.consumer.auto-offset-reset", "earliest");
        properties.put("spring.kafka.consumer.key-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        properties.put("spring.kafka.consumer.value-deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        properties.put("spring.kafka.producer.key-serializer", "org.apache.kafka.common.serialization.StringSerializer");
        properties.put("spring.kafka.producer.value-serializer", "org.apache.kafka.common.serialization.StringSerializer");
        properties.put("spring.data.mongodb.uri", MONGODB.getReplicaSetUrl("reliable_message_sample_test"));
        properties.put("server.port", "0");
        properties.put("quick.reliable-message.enabled", "true");
        properties.put("quick.reliable-message.source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-source-system", sourceSystem);
        properties.put("quick.reliable-message.producer.default-subtype", "DEFAULT");
        properties.put("quick.reliable-message.producer.default-sync-timeout", "15s");
        properties.put("quick.reliable-message.publishers.orderPaid.type", "ORDER_PAID");
        properties.put("quick.reliable-message.publishers.inventorySync.type", "INVENTORY_SYNC");
        properties.put("quick.reliable-message.publishers.inventoryNotify.type", "INVENTORY_NOTIFY");
        properties.put("quick.reliable-message.publishers.retryThenPark.type", "RETRY_THEN_PARK_SAMPLE");
        properties.put("quick.reliable-message.kafka.bindings.orderPaid.topic", "reliable-message-demo-order-paid");
        properties.put("quick.reliable-message.kafka.bindings.inventorySync.topic", "reliable-message-demo-inventory-sync");
        properties.put("quick.reliable-message.kafka.bindings.inventoryNotify.topic", "reliable-message-demo-inventory-notify");
        properties.put("quick.reliable-message.kafka.bindings.retryThenPark.topic", "reliable-message-demo-retry-then-park");
        properties.put("quick.reliable-message.kafka.publishers.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.kafka.publishers.inventorySync.binding", "inventorySync");
        properties.put("quick.reliable-message.kafka.publishers.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.kafka.publishers.retryThenPark.binding", "retryThenPark");
        properties.put("quick.reliable-message.consumer.auto-startup", "true");
        properties.put("quick.reliable-message.subscriptions.orderPaid.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.orderPaid.timeout", "15s");
        properties.put("quick.reliable-message.kafka.subscriptions.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.kafka.subscriptions.orderPaid.group", "reliable-message-demo-order-paid-group");
        properties.put("quick.reliable-message.kafka.subscriptions.orderPaid.client-id-prefix", "order-paid-projection");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.inventoryNotify.timeout", "15s");
        properties.put("quick.reliable-message.kafka.subscriptions.inventoryNotify.binding", "inventoryNotify");
        properties.put("quick.reliable-message.kafka.subscriptions.inventoryNotify.group", "reliable-message-demo-inventory-notify-group");
        properties.put("quick.reliable-message.kafka.subscriptions.inventoryNotify.client-id-prefix", "inventory-notify-consumer");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.concurrency", "1");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.timeout", "5s");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.failure-policy", "RETRY_THEN_PARK");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.retry.max-attempts", "3");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.retry.initial-backoff", "100ms");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.retry.multiplier", "1.0");
        properties.put("quick.reliable-message.subscriptions.retryThenPark.retry.max-backoff", "100ms");
        properties.put("quick.reliable-message.kafka.subscriptions.retryThenPark.binding", "retryThenPark");
        properties.put("quick.reliable-message.kafka.subscriptions.retryThenPark.group", "reliable-message-demo-retry-then-park-group");
        properties.put("quick.reliable-message.kafka.subscriptions.retryThenPark.client-id-prefix", "retry-then-park-consumer");
        properties.put("quick.reliable-message.consumer.default-timeout", "5s");
        properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
        properties.put("quick.reliable-message.consumer.batch-commit-size", "1");
        properties.put("quick.reliable-message.compensation.enabled", "false");
        properties.put("quick.reliable-message.ops.enabled", "true");
        properties.put("management.endpoints.web.exposure.include", "health,metrics,prometheus,reliableMessageOps");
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
     * sample 自身的 application.yml 固定了演示端口，测试阶段需要用命令行参数覆盖，
     * 否则 SpringApplicationBuilder.properties(...) 只会以默认属性注入，优先级低于 application.yml。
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

    private JsonNode awaitParkedRecords(HttpClient httpClient,
                                        ObjectMapper objectMapper,
                                        String url,
                                        String expectedGroupId,
                                        Duration timeout) throws Exception {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        JsonNode latest = objectMapper.createObjectNode();
        while (System.currentTimeMillis() < deadline) {
            latest = getJson(httpClient, objectMapper, url);
            for (JsonNode item : latest.path("items")) {
                if (expectedGroupId.equals(item.path("groupId").asText())) {
                    return latest;
                }
            }
            sleepSilently(100L);
        }
        assertThat(latest.path("items"))
                .anySatisfy(item -> assertThat(item.path("groupId").asText()).isEqualTo(expectedGroupId));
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
