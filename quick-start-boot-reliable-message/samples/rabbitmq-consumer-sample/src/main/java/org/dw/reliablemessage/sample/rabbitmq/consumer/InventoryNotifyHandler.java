package org.dw.reliablemessage.sample.rabbitmq.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 接口模式订阅糖衣示例。
 */
@Component("inventoryNotifyHandler")
public class InventoryNotifyHandler implements ReliableMessageHandler<InventoryNotifyHandler.InventoryNotifyPayload> {

    private final RabbitmqConsumerSampleStateStore stateStore;

    public InventoryNotifyHandler(RabbitmqConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public void handle(ReliableMessage<InventoryNotifyPayload> message) {
        InventoryNotifyPayload payload = message.getPayload();
        stateStore.add("handler-subscription:" + payload.orderNo() + ":" + payload.content());
    }

    public record InventoryNotifyPayload(String orderNo, String content) {
    }

}
