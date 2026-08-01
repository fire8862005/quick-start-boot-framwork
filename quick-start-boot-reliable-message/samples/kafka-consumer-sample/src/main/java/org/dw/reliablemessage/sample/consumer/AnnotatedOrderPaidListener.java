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

    @ReliableMessageListener(subscription = "orderPaid")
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
