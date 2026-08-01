package org.dw.reliablemessage.api.constant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReliableMessageProvidersTest {

    @Test
    void shouldExposeStableProviderNames() {
        assertThat(ReliableMessageProviders.KAFKA).isEqualTo("kafka");
        assertThat(ReliableMessageProviders.PULSAR).isEqualTo("pulsar");
        assertThat(ReliableMessageProviders.RABBITMQ).isEqualTo("rabbitmq");
        assertThat(ReliableMessageProviders.ROCKETMQ).isEqualTo("rocketmq");
    }

}
