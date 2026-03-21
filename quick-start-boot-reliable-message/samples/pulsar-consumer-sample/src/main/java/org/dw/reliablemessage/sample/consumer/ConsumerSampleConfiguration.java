package org.dw.reliablemessage.sample.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.pulsar.api.spec.PulsarSubscriptionSpec;
import org.dw.reliablemessage.pulsar.api.spec.PulsarSubscriptionType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Pulsar 消费者示例配置。
 */
@Configuration
public class ConsumerSampleConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return PulsarSubscriptionSpec.builder()
                .tenant("public")
                .namespace("default")
                .topic("demo-inventory-sync")
                .subscriptionName("inventory-sync-sub")
                .subscriptionType(PulsarSubscriptionType.SHARED)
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
