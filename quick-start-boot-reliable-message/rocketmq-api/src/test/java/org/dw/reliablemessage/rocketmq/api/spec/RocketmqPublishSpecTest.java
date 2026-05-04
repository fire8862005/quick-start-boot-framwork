package org.dw.reliablemessage.rocketmq.api.spec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * RocketMQ 发布规格测试。
 */
class RocketmqPublishSpecTest {

    @Test
    void shouldCarryBusinessDigestToReliableMessage() {
        RocketmqPublishSpec<String> spec = RocketmqPublishSpec.<String>builder()
                .topic("order-paid")
                .tag("paid")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .businessDigest("order-paid-ORD-1")
                .build();

        assertThat(spec.getBusinessDigest()).isEqualTo("order-paid-ORD-1");
        assertThat(spec.toReliableMessage().getBusinessDigest()).isEqualTo("order-paid-ORD-1");
    }
}
