package org.dw.reliablemessage.kafka.api.spec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Kafka 发布规格测试。
 */
class KafkaPublishSpecTest {

    @Test
    void shouldAllowNullPartition() {
        KafkaPublishSpec<String> spec = KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .build();

        assertThat(spec.getPartition()).isNull();
    }

    @Test
    void shouldAllowNonNegativePartition() {
        KafkaPublishSpec<String> spec = KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .partition(3)
                .build();

        assertThat(spec.getPartition()).isEqualTo(3);
    }

    @Test
    void shouldRetainConfiguredHeaders() {
        KafkaPublishSpec<String> spec = KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .header("x-demo", "value")
                .build();

        assertThat(spec.getHeaders()).containsEntry("x-demo", "value");
    }

    @Test
    void shouldMergeBatchHeaders() {
        KafkaPublishSpec<String> spec = KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .headers(Map.of("x-a", "1", "x-b", "2"))
                .build();

        assertThat(spec.getHeaders()).containsEntry("x-a", "1");
        assertThat(spec.getHeaders()).containsEntry("x-b", "2");
    }

    @Test
    void shouldCarryBusinessDigestToReliableMessage() {
        KafkaPublishSpec<String> spec = KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .businessDigest("order-paid-ORD-1")
                .build();

        assertThat(spec.getBusinessDigest()).isEqualTo("order-paid-ORD-1");
        assertThat(spec.toReliableMessage().getBusinessDigest()).isEqualTo("order-paid-ORD-1");
    }

    @Test
    void shouldRejectNegativePartition() {
        assertThatThrownBy(() -> KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("TYPE")
                .messageKey("key-a")
                .payload("payload")
                .partition(-1)
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("partition");
    }
}
