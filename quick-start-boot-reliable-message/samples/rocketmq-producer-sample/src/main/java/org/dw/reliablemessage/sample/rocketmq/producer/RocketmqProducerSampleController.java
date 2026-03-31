package org.dw.reliablemessage.sample.rocketmq.producer;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rocketmq.api.RocketmqReliableMessageOperations;
import org.dw.reliablemessage.rocketmq.api.nativeaccess.RocketmqNativeAccess;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqPublishSpec;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RocketMQ 生产者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/rocketmq/producer")
public class RocketmqProducerSampleController {

    private final ReliableMessageGateway reliableMessageGateway;
    private final RocketmqReliableMessageOperations rocketmqReliableMessageOperations;
    private final RocketmqNativeAccess rocketmqNativeAccess;

    public RocketmqProducerSampleController(ReliableMessageGateway reliableMessageGateway,
                                            RocketmqReliableMessageOperations rocketmqReliableMessageOperations,
                                            RocketmqNativeAccess rocketmqNativeAccess) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.rocketmqReliableMessageOperations = rocketmqReliableMessageOperations;
        this.rocketmqNativeAccess = rocketmqNativeAccess;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-rocketmq-producer-sample", "status", "UP");
    }

    @PostMapping("/send/order-paid")
    public ReliableMessageSendResult sendOrderPaid(@RequestBody ProducerSampleRequest request) {
        return reliableMessageGateway.sendSync("orderPaid", request.orderNo(), request);
    }

    @PostMapping("/send/inventory-sync")
    public CompletableFuture<ReliableMessageSendResult> sendInventorySync(@RequestBody ProducerSampleRequest request) {
        return reliableMessageGateway.sendAsync("inventorySync", request.orderNo(), request);
    }

    @PostMapping("/send/inventory-notify")
    public CompletableFuture<ReliableMessageSendResult> sendInventoryNotify(@RequestBody ProducerSampleRequest request) {
        return reliableMessageGateway.sendAsync("inventoryNotify", request.orderNo(), request);
    }

    @PostMapping("/send/expert/order-paid")
    public ReliableMessageSendResult sendExpertOrderPaid(@RequestBody ProducerSampleRequest request) {
        return rocketmqReliableMessageOperations.sendSync(RocketmqPublishSpec.<ProducerSampleRequest>builder()
                .topic("reliable-message-demo-order-paid")
                .tag("order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("rocketmq-producer-sample")
                .build());
    }

    @PostMapping("/send/expert/order-paid-group")
    public ReliableMessageSendResult sendExpertOrderPaidWithMessageGroup(@RequestBody ProducerSampleRequest request) {
        return rocketmqReliableMessageOperations.sendSync(RocketmqPublishSpec.<ProducerSampleRequest>builder()
                .topic("reliable-message-demo-order-paid")
                .tag("order-paid")
                .messageGroup(request.orderNo())
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("rocketmq-producer-sample")
                .timeout(Duration.ofSeconds(3))
                .build());
    }

    @PostMapping("/send/native/raw")
    public Map<String, Object> sendNativeRaw(@RequestBody ProducerSampleRequest request) {
        rocketmqNativeAccess.rocketMQTemplate()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 RocketMQTemplate"))
                .syncSend("reliable-message-demo-native-raw:native", request.content());
        return Map.of(
                "success", true,
                "mode", "native",
                "destination", "reliable-message-demo-native-raw:native"
        );
    }

    public record ProducerSampleRequest(String orderNo, String content) {
    }
}
