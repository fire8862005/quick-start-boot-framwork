package org.dw.reliablemessage.sample.rabbitmq.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqSubscriptionSpec;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 消费者示例配置。
 */
@Configuration
public class RabbitmqConsumerSampleTopologyConfiguration {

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

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return RabbitmqSubscriptionSpec.builder()
                .exchange("reliable.message.demo.exchange")
                .queue("reliable.message.demo.inventory-sync.queue")
                .bindingKey("inventory.sync")
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build()
                .toListenerDefinition("inventorySyncHandler", InventorySyncHandler.InventorySyncPayload.class);
    }

    @Bean
    public ListenerDefinition inventoryNotifyListenerDefinition() {
        return ListenerDefinition.forHandler("inventoryNotifyHandler", InventoryNotifyHandler.InventoryNotifyPayload.class)
                .subscription("inventoryNotify")
                .build();
    }
}
