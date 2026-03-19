package org.dw.reliablemessage.sample.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * 注解模式监听器示例。
 */
@Component
public class AnnotatedOrderPaidListener {

    private final ConsumerSampleStateStore stateStore;

    public AnnotatedOrderPaidListener(ConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @ReliableMessageListener(
            topic = "reliable-message-demo-order-paid",
            group = "reliable-message-demo-order-paid-group",
            concurrency = 1,
            payloadType = OrderPaidPayload.class,
            timeoutMs = 15000L
    )
    public void onOrderPaid(OrderPaidPayload payload) {
        stateStore.add("annotated:" + payload.orderNo() + ":" + payload.content());
    }

    /**
     * 注解模式载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record OrderPaidPayload(String orderNo, String content) {
    }
}
