package org.dw.reliablemessage.sample.producer;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.apache.pulsar.client.api.Schema;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.pulsar.api.PulsarReliableMessageOperations;
import org.dw.reliablemessage.pulsar.api.nativeaccess.PulsarNativeAccess;
import org.dw.reliablemessage.pulsar.api.spec.PulsarPublishSpec;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pulsar 生产者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/pulsar/producer")
public class PulsarProducerSampleController {

    private final ReliableMessageGateway reliableMessageGateway;
    private final PulsarReliableMessageOperations pulsarReliableMessageOperations;
    private final PulsarNativeAccess pulsarNativeAccess;
    private final ObjectMapper objectMapper;

    public PulsarProducerSampleController(ReliableMessageGateway reliableMessageGateway,
                                          PulsarReliableMessageOperations pulsarReliableMessageOperations,
                                          PulsarNativeAccess pulsarNativeAccess,
                                          ObjectMapper objectMapper) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.pulsarReliableMessageOperations = pulsarReliableMessageOperations;
        this.pulsarNativeAccess = pulsarNativeAccess;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-pulsar-producer-sample", "status", "UP");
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
        return pulsarReliableMessageOperations.sendSync(PulsarPublishSpec.<ProducerSampleRequest>builder()
                .tenant("public")
                .namespace("default")
                .topic("demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("pulsar-producer-sample")
                .build());
    }

    @PostMapping("/send/expert/order-paid-timeout")
    public ReliableMessageSendResult sendExpertOrderPaidWithTimeout(@RequestBody ProducerSampleRequest request) {
        return pulsarReliableMessageOperations.sendSync(PulsarPublishSpec.<ProducerSampleRequest>builder()
                .tenant("public")
                .namespace("default")
                .topic("demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("pulsar-producer-sample")
                .property("x-producer-mode", "expert")
                .timeout(Duration.ofSeconds(3))
                .build());
    }

    @PostMapping("/send/native/raw")
    public Map<String, Object> sendNativeRaw(@RequestBody ProducerSampleRequest request) throws Exception {
        org.apache.pulsar.client.api.MessageId messageId = pulsarNativeAccess.pulsarClient()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 PulsarClient"))
                .newProducer(Schema.STRING)
                .topic("persistent://public/default/demo-native-raw")
                .create()
                .newMessage()
                .key(request.orderNo())
                .value(objectMapper.writeValueAsString(request))
                .sendAsync()
                .get(3, TimeUnit.SECONDS);
        return Map.of(
                "success", true,
                "mode", "native",
                "topic", "persistent://public/default/demo-native-raw",
                "messageId", messageId.toString()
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
