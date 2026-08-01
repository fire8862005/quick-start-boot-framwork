package org.dw.reliablemessage.sample.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * 接口模式监听器示例。
 */
@Component("inventorySyncHandler")
public class InventorySyncHandler implements ReliableMessageHandler<InventorySyncHandler.InventorySyncPayload> {

    private final ConsumerSampleStateStore stateStore;

    public InventorySyncHandler(ConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public void handle(ReliableMessage<InventorySyncPayload> message) {
        InventorySyncPayload payload = message.getPayload();
        stateStore.add("handler:" + payload.orderNo() + ":" + payload.content());
    }

    /**
     * 接口模式载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record InventorySyncPayload(String orderNo, String content) {
    }

}
