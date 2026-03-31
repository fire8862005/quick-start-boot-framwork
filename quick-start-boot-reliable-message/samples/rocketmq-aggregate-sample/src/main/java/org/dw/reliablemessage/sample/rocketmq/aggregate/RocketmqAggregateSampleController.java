package org.dw.reliablemessage.sample.rocketmq.aggregate;

import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RocketMQ 收发一体示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/rocketmq/aggregate")
public class RocketmqAggregateSampleController {

    private final ReliableMessageGateway reliableMessageGateway;
    private final RocketmqAggregateSampleStateStore stateStore;

    public RocketmqAggregateSampleController(ReliableMessageGateway reliableMessageGateway,
                                             RocketmqAggregateSampleStateStore stateStore) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.stateStore = stateStore;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-rocketmq-aggregate-sample", "status", "UP");
    }

    @PostMapping("/send/order-paid")
    public ReliableMessageSendResult sendOrderPaid(@RequestBody RocketmqAggregateOrderPaidListener.AggregateOrderPaidPayload payload) {
        return reliableMessageGateway.sendSync("aggregateOrderPaid", payload.orderNo(), payload);
    }

    @GetMapping("/events")
    public List<String> events() {
        return stateStore.snapshot();
    }
}
