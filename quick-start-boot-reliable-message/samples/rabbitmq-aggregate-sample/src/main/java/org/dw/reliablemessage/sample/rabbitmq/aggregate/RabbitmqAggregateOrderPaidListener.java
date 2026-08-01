package org.dw.reliablemessage.sample.rabbitmq.aggregate;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 收发一体注解监听器示例。
 */
@Component
public class RabbitmqAggregateOrderPaidListener {

    private final RabbitmqAggregateSampleStateStore stateStore;

    public RabbitmqAggregateOrderPaidListener(RabbitmqAggregateSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @ReliableMessageListener(subscription = "aggregateOrderPaid")
    public void onOrderPaid(AggregateOrderPaidPayload payload) {
        stateStore.add("aggregate:" + payload.orderNo() + ":" + payload.content());
    }

    public record AggregateOrderPaidPayload(String orderNo, String content) {
    }

}
