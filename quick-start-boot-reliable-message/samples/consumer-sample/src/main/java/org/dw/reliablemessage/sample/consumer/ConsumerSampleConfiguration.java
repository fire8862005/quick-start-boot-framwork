package org.dw.reliablemessage.sample.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 消费者示例配置。
 */
@Configuration
public class ConsumerSampleConfiguration {

    @Bean
    public ListenerDefinition inventorySyncListenerDefinition() {
        return ListenerDefinition.forHandler("inventorySyncHandler", InventorySyncHandler.InventorySyncPayload.class)
                .id("inventorySyncHandlerDefinition")
                .topic("reliable-message-demo-inventory-sync")
                .group("reliable-message-demo-inventory-sync-group")
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build();
    }
}
