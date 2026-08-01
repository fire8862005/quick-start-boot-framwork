package org.dw.reliablemessage.sample.rocketmq.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 注解模式监听器示例。
 */
@Component
public class AnnotatedOrderPaidListener {

    private final RocketmqConsumerSampleStateStore stateStore;

    public AnnotatedOrderPaidListener(RocketmqConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @ReliableMessageListener(subscription = "orderPaid")
    public void onOrderPaid(OrderPaidPayload payload) {
        stateStore.add("annotated:" + payload.orderNo() + ":" + payload.content());
    }

    public record OrderPaidPayload(String orderNo, String content) {
    }

}
