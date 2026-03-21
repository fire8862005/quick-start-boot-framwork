package org.dw.reliablemessage.pulsar.api.spec;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.junit.jupiter.api.Test;

/**
 * Pulsar 订阅规格测试。
 */
class PulsarSubscriptionSpecTest {

    @Test
    void shouldConvertToListenerDefinition() {
        ListenerDefinition definition = PulsarSubscriptionSpec.builder()
                .tenant("public")
                .namespace("reliable-message")
                .topic("order-paid")
                .subscriptionName("order-paid-sub")
                .subscriptionType(PulsarSubscriptionType.KEY_SHARED)
                .concurrency(2)
                .timeout(Duration.ofSeconds(15))
                .build()
                .toListenerDefinition("orderPaidHandler", String.class);

        assertThat(definition.getTopic()).isEqualTo("persistent://public/reliable-message/order-paid");
        assertThat(definition.getGroup()).isEqualTo("order-paid-sub");
        assertThat(definition.getSubscriptionType()).isEqualTo("KEY_SHARED");
        assertThat(definition.getConcurrency()).isEqualTo(2);
    }
}
