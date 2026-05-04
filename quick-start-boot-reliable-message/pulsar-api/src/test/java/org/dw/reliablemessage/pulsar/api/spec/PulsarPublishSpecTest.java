package org.dw.reliablemessage.pulsar.api.spec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Pulsar 发布规格测试。
 */
class PulsarPublishSpecTest {

    @Test
    void shouldBuildPersistentTopicFromTenantNamespaceAndTopic() {
        PulsarPublishSpec<String> spec = PulsarPublishSpec.<String>builder()
                .tenant("public")
                .namespace("reliable-message")
                .topic("order-paid")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .build();

        assertThat(spec.destinationTopic()).isEqualTo("persistent://public/reliable-message/order-paid");
    }

    @Test
    void shouldRetainExplicitProperties() {
        PulsarPublishSpec<String> spec = PulsarPublishSpec.<String>builder()
                .tenant("public")
                .namespace("reliable-message")
                .topic("order-paid")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .properties(Map.of("x-a", "1", "x-b", "2"))
                .timeout(Duration.ofSeconds(3))
                .build();

        assertThat(spec.getProperties()).containsEntry("x-a", "1");
        assertThat(spec.getProperties()).containsEntry("x-b", "2");
        assertThat(spec.getTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void shouldCarryBusinessDigestToReliableMessage() {
        PulsarPublishSpec<String> spec = PulsarPublishSpec.<String>builder()
                .tenant("public")
                .namespace("reliable-message")
                .topic("order-paid")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .businessDigest("order-paid-ORD-1")
                .build();

        assertThat(spec.getBusinessDigest()).isEqualTo("order-paid-ORD-1");
        assertThat(spec.toReliableMessage().getBusinessDigest()).isEqualTo("order-paid-ORD-1");
    }

    @Test
    void shouldRejectBlankTopic() {
        assertThatThrownBy(() -> PulsarPublishSpec.<String>builder()
                .tenant("public")
                .namespace("reliable-message")
                .topic(" ")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .build()).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("topic");
    }
}
