package org.dw.reliablemessage.sample.aggregate;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * Pulsar 收发一体注解监听器示例。
 */
@Component
public class AggregateOrderPaidListener {

    private final AggregateSampleStateStore stateStore;

    public AggregateOrderPaidListener(AggregateSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @ReliableMessageListener(subscription = "aggregateOrderPaid")
    public void onOrderPaid(AggregateOrderPaidPayload payload) {
        stateStore.add("aggregate:" + payload.orderNo() + ":" + payload.content());
    }

    public record AggregateOrderPaidPayload(String orderNo, String content) {
    }

}
