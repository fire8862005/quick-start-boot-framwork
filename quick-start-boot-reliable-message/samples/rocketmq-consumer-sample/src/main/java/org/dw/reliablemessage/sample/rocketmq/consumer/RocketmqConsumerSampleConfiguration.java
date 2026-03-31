package org.dw.reliablemessage.sample.rocketmq.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqSubscriptionSpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RocketMQ 消费者示例配置。
 */
@Configuration
public class RocketmqConsumerSampleConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return RocketmqSubscriptionSpec.builder()
                .topic("reliable-message-demo-inventory-sync")
                .tag("inventory-sync")
                .consumerGroup("reliable-message-demo-inventory-sync-group")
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
