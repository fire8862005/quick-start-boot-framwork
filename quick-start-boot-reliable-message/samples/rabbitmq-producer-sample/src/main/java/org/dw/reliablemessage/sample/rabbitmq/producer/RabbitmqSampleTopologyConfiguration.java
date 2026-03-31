package org.dw.reliablemessage.sample.rabbitmq.producer;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 示例拓扑声明。
 */
@Configuration
public class RabbitmqSampleTopologyConfiguration {

    @Bean
    public Declarables rabbitmqSampleDeclarables() {
        TopicExchange exchange = new TopicExchange("reliable.message.demo.exchange", true, false);
        Queue orderPaidQueue = new Queue("reliable.message.demo.order-paid.queue", true);
        Queue inventorySyncQueue = new Queue("reliable.message.demo.inventory-sync.queue", true);
        Queue inventoryNotifyQueue = new Queue("reliable.message.demo.inventory-notify.queue", true);
        return new Declarables(
                exchange,
                orderPaidQueue,
                inventorySyncQueue,
                inventoryNotifyQueue,
                BindingBuilder.bind(orderPaidQueue).to(exchange).with("order.*"),
                BindingBuilder.bind(inventorySyncQueue).to(exchange).with("inventory.sync"),
                BindingBuilder.bind(inventoryNotifyQueue).to(exchange).with("inventory.notify")
        );
    }
}
