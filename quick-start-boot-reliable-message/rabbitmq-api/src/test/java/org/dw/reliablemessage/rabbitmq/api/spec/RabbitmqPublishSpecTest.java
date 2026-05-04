package org.dw.reliablemessage.rabbitmq.api.spec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * RabbitMQ 发布规格测试。
 */
class RabbitmqPublishSpecTest {

    @Test
    void shouldCarryBusinessDigestToReliableMessage() {
        RabbitmqPublishSpec<String> spec = RabbitmqPublishSpec.<String>builder()
                .exchange("order-exchange")
                .routingKey("order.paid")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .businessDigest("order-paid-ORD-1")
                .build();

        assertThat(spec.getBusinessDigest()).isEqualTo("order-paid-ORD-1");
        assertThat(spec.toReliableMessage().getBusinessDigest()).isEqualTo("order-paid-ORD-1");
    }
}
