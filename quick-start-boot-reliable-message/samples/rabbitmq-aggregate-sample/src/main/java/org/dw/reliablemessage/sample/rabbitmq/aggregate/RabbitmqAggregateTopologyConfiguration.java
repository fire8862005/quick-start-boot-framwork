package org.dw.reliablemessage.sample.rabbitmq.aggregate;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 收发一体示例拓扑。
 */
@Configuration
public class RabbitmqAggregateTopologyConfiguration {

    @Bean
    public Declarables rabbitmqAggregateDeclarables() {
        TopicExchange exchange = new TopicExchange("reliable.message.demo.aggregate.exchange", true, false);
        Queue queue = new Queue("reliable.message.demo.aggregate.order-paid.queue", true);
        return new Declarables(
                exchange,
                queue,
                BindingBuilder.bind(queue).to(exchange).with("aggregate.order.*")
        );
    }
}
