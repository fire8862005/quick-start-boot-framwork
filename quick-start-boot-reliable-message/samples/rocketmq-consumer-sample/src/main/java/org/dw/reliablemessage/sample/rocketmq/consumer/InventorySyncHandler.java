package org.dw.reliablemessage.sample.rocketmq.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 接口模式监听器示例。
 */
@Component("inventorySyncHandler")
public class InventorySyncHandler implements ReliableMessageHandler<InventorySyncHandler.InventorySyncPayload> {

    private final RocketmqConsumerSampleStateStore stateStore;

    public InventorySyncHandler(RocketmqConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public void handle(ReliableMessage<InventorySyncPayload> message) {
        InventorySyncPayload payload = message.getPayload();
        stateStore.add("handler:" + payload.orderNo() + ":" + payload.content());
    }

    public record InventorySyncPayload(String orderNo, String content) {
    }

}
