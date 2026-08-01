package org.dw.reliablemessage.sample.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * 接口模式订阅糖衣示例。
 */
@Component("inventoryNotifyHandler")
public class InventoryNotifyHandler implements ReliableMessageHandler<InventoryNotifyHandler.InventoryNotifyPayload> {

    private final ConsumerSampleStateStore stateStore;

    public InventoryNotifyHandler(ConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public void handle(ReliableMessage<InventoryNotifyPayload> message) {
        InventoryNotifyPayload payload = message.getPayload();
        stateStore.add("handler-subscription:" + payload.orderNo() + ":" + payload.content());
    }

    /**
     * 接口模式订阅糖衣载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record InventoryNotifyPayload(String orderNo, String content) {
    }

}
