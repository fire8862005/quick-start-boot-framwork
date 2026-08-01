package org.dw.reliablemessage.rabbitmq.api.spec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * RabbitMQ destination 测试。
 */
class RabbitmqDestinationTest {

    @Test
    void shouldEncodeAndParseSyntheticTopic() {
        RabbitmqDestination destination = new RabbitmqDestination("demo.exchange", "order.paid", "order.queue",
                "order.*");

        String topic = destination.toTopic();
        RabbitmqDestination parsed = RabbitmqDestination.parse(topic);

        assertThat(parsed.exchange()).isEqualTo("demo.exchange");
        assertThat(parsed.routingKey()).isEqualTo("order.paid");
        assertThat(parsed.queue()).isEqualTo("order.queue");
        assertThat(parsed.bindingKey()).isEqualTo("order.*");
    }

}
