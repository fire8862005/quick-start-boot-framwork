package org.dw.reliablemessage.rocketmq.api.spec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * RocketMQ destination 测试。
 */
class RocketmqDestinationTest {

    @Test
    void shouldEncodeAndParseSyntheticTopic() {
        RocketmqDestination destination = new RocketmqDestination("demo-topic", "order-paid", "order-group");

        String topic = destination.toTopic();
        RocketmqDestination parsed = RocketmqDestination.parse(topic);

        assertThat(parsed.topic()).isEqualTo("demo-topic");
        assertThat(parsed.tag()).isEqualTo("order-paid");
        assertThat(parsed.messageGroup()).isEqualTo("order-group");
    }

}
