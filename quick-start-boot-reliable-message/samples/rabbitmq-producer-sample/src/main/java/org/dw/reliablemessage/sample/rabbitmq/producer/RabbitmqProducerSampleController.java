package org.dw.reliablemessage.sample.rabbitmq.producer;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rabbitmq.api.RabbitmqReliableMessageOperations;
import org.dw.reliablemessage.rabbitmq.api.nativeaccess.RabbitmqNativeAccess;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqPublishSpec;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RabbitMQ 生产者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/rabbitmq/producer")
public class RabbitmqProducerSampleController {

    private final ReliableMessageGateway reliableMessageGateway;
    private final RabbitmqReliableMessageOperations rabbitmqReliableMessageOperations;
    private final RabbitmqNativeAccess rabbitmqNativeAccess;

    public RabbitmqProducerSampleController(ReliableMessageGateway reliableMessageGateway,
                                            RabbitmqReliableMessageOperations rabbitmqReliableMessageOperations,
                                            RabbitmqNativeAccess rabbitmqNativeAccess) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.rabbitmqReliableMessageOperations = rabbitmqReliableMessageOperations;
        this.rabbitmqNativeAccess = rabbitmqNativeAccess;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-rabbitmq-producer-sample", "status", "UP");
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
        return rabbitmqReliableMessageOperations.sendSync(RabbitmqPublishSpec.<ProducerSampleRequest>builder()
                .exchange("reliable.message.demo.exchange")
                .routingKey("order.paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("rabbitmq-producer-sample")
                .build());
    }

    @PostMapping("/send/expert/order-paid-timeout")
    public ReliableMessageSendResult sendExpertOrderPaidWithTimeout(@RequestBody ProducerSampleRequest request) {
        return rabbitmqReliableMessageOperations.sendSync(RabbitmqPublishSpec.<ProducerSampleRequest>builder()
                .exchange("reliable.message.demo.exchange")
                .routingKey("order.paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("rabbitmq-producer-sample")
                .header("x-producer-mode", "expert")
                .timeout(Duration.ofSeconds(3))
                .build());
    }

    @PostMapping("/send/native/raw")
    public Map<String, Object> sendNativeRaw(@RequestBody ProducerSampleRequest request) {
        rabbitmqNativeAccess.rabbitTemplate()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 RabbitTemplate"))
                .convertAndSend("reliable.message.demo.exchange", "native.raw", request.content());
        return Map.of(
                "success", true,
                "mode", "native",
                "exchange", "reliable.message.demo.exchange",
                "routingKey", "native.raw"
        );
    }

    /**
     * 生产者示例请求。
     *
     * @param orderNo 订单号
     * @param content 消息内容
     */
    public record ProducerSampleRequest(String orderNo, String content) {
    }
}
