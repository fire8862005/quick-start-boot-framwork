package org.dw.reliablemessage.sample.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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
        try (ConfigurableApplicationContext consumerContext = startConsumerSample();
             ConfigurableApplicationContext producerContext = startProducerSample()) {
            HttpClient httpClient = HttpClient.newHttpClient();
            ObjectMapper objectMapper = producerContext.getBean(ObjectMapper.class);
            String producerBaseUrl = "http://127.0.0.1:" + localPort(producerContext) + "/reliable-message/sample/producer";
            String consumerBaseUrl = "http://127.0.0.1:" + localPort(consumerContext) + "/reliable-message/sample/consumer";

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

            assertThat(syncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncResult.path("success").asBoolean()).isTrue();
            assertThat(asyncSubscriptionResult.path("success").asBoolean()).isTrue();
            assertThat(expertResult.path("success").asBoolean()).isTrue();
            assertThat(expertTimeoutResult.path("success").asBoolean()).isTrue();

            JsonNode consumerHealth = awaitEvents(httpClient, objectMapper, consumerBaseUrl + "/health", 5, Duration.ofSeconds(20));
            assertThat(extractEvents(consumerHealth))
                    .contains(
                            "annotated:ORD-S-1:order-paid",
                            "handler:ORD-S-2:inventory-sync",
                            "handler-subscription:ORD-S-3:inventory-notify",
                            "annotated:ORD-S-4:expert-order-paid",
                            "annotated:ORD-S-5:expert-timeout"
                    );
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

    private ConfigurableApplicationContext startProducerSample() {
        return new SpringApplicationBuilder(ReliableMessageProducerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .properties(sharedProperties("producer-sample-test"))
                .run();
    }

    private ConfigurableApplicationContext startConsumerSample() {
        return new SpringApplicationBuilder(ReliableMessageConsumerSampleApplication.class)
                .web(WebApplicationType.SERVLET)
                .properties(sharedProperties("consumer-sample-test"))
                .run();
    }

    private Map<String, Object> sharedProperties(String sourceSystem) {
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
        properties.put("quick.reliable-message.kafka.bindings.orderPaid.topic", "reliable-message-demo-order-paid");
        properties.put("quick.reliable-message.kafka.bindings.inventorySync.topic", "reliable-message-demo-inventory-sync");
        properties.put("quick.reliable-message.kafka.bindings.inventoryNotify.topic", "reliable-message-demo-inventory-notify");
        properties.put("quick.reliable-message.kafka.publishers.orderPaid.binding", "orderPaid");
        properties.put("quick.reliable-message.kafka.publishers.inventorySync.binding", "inventorySync");
        properties.put("quick.reliable-message.kafka.publishers.inventoryNotify.binding", "inventoryNotify");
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
        properties.put("quick.reliable-message.consumer.default-timeout", "5s");
        properties.put("quick.reliable-message.consumer.poll-timeout", "100ms");
        properties.put("quick.reliable-message.consumer.batch-commit-size", "1");
        properties.put("quick.reliable-message.compensation.enabled", "false");
        return properties;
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
}
