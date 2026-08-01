package org.dw.reliablemessage.sample.consumer;

import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.springframework.stereotype.Component;

/**
 * RETRY_THEN_PARK 策略演示监听器。
 * <p>
 * 这个监听器会故意抛异常，用来观察“首次消费失败 -> 应用侧重试 -> 耗尽后停车”的完整链路。
 */
@Component
public class RetryThenParkOrderListener {

    private final ConsumerSampleStateStore stateStore;

    public RetryThenParkOrderListener(ConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @ReliableMessageListener(id = "retryThenParkFailingListener", subscription = "retryThenPark")
    public void onRetryThenPark(RetryThenParkPayload payload) {
        int attempt = stateStore.nextAttempt("retryThenPark", payload.orderNo());
        stateStore.add("retry-then-park-attempt:" + payload.orderNo() + ":" + attempt + ":" + payload.content());
        throw new IllegalStateException("sample 故意失败，触发 RETRY_THEN_PARK: " + payload.orderNo());
    }

    /**
     * 可重试消费演示载荷。
     *
     * @param orderNo 订单号
     * @param content 业务内容
     */
    public record RetryThenParkPayload(String orderNo, String content) {
    }

}
