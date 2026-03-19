package org.dw.reliablemessage.sample.producer;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 生产者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/producer")
public class ProducerSampleController {

    private final ReliableMessageGateway reliableMessageGateway;

    public ProducerSampleController(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-producer-sample", "status", "UP");
    }

    @PostMapping("/send/order-paid")
    public ReliableMessageSendResult sendOrderPaid(@RequestBody ProducerSampleRequest request) {
        ReliableMessage<ProducerSampleRequest> message = buildMessage(
                "reliable-message-demo-order-paid",
                "ORDER_PAID",
                request.orderNo(),
                request
        );
        return reliableMessageGateway.sendSync(message);
    }

    @PostMapping("/send/inventory-sync")
    public CompletableFuture<ReliableMessageSendResult> sendInventorySync(@RequestBody ProducerSampleRequest request) {
        ReliableMessage<ProducerSampleRequest> message = buildMessage(
                "reliable-message-demo-inventory-sync",
                "INVENTORY_SYNC",
                request.orderNo(),
                request
        );
        return reliableMessageGateway.sendAsync(message);
    }

    private ReliableMessage<ProducerSampleRequest> buildMessage(String topic, String type, String key,
                                                                ProducerSampleRequest request) {
        ReliableMessage<ProducerSampleRequest> message = ReliableMessage.of(topic, type, "DEFAULT", key, request);
        message.setHeader(new ReliableMessageHeader(null, null, "producer-sample", null, Instant.now()));
        return message;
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
