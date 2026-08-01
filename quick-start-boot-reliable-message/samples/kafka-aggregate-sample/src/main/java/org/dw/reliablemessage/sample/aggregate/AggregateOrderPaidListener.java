package org.dw.reliablemessage.sample.aggregate;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * 收发一体注解监听器示例。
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

    /**
     * 收发一体载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record AggregateOrderPaidPayload(String orderNo, String content) {
    }

}
