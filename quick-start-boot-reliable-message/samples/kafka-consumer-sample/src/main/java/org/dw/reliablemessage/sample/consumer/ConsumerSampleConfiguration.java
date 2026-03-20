package org.dw.reliablemessage.sample.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.kafka.api.spec.KafkaSubscriptionSpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 消费者示例配置。
 */
@Configuration
public class ConsumerSampleConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return KafkaSubscriptionSpec.builder()
                .topic("reliable-message-demo-inventory-sync")
                .group("reliable-message-demo-inventory-sync-group")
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
