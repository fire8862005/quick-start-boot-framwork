package org.dw.reliablemessage.sample.aggregate;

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
 * Pulsar 收发一体示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/pulsar/aggregate")
public class AggregateSampleController {

    private final ReliableMessageGateway reliableMessageGateway;
    private final AggregateSampleStateStore stateStore;

    public AggregateSampleController(ReliableMessageGateway reliableMessageGateway,
                                     AggregateSampleStateStore stateStore) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.stateStore = stateStore;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-pulsar-aggregate-sample", "status", "UP");
    }

    @PostMapping("/send/order-paid")
    public ReliableMessageSendResult sendOrderPaid(@RequestBody AggregateOrderPaidListener.AggregateOrderPaidPayload payload) {
        return reliableMessageGateway.sendSync("aggregateOrderPaid", payload.orderNo(), payload);
    }

    @GetMapping("/events")
    public List<String> events() {
        return stateStore.snapshot();
    }
}
