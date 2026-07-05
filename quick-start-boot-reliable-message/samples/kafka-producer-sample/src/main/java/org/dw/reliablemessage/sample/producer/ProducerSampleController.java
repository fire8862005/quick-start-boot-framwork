package org.dw.reliablemessage.sample.producer;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.kafka.api.KafkaReliableMessageOperations;
import org.dw.reliablemessage.kafka.api.nativeaccess.KafkaNativeAccess;
import org.dw.reliablemessage.kafka.api.spec.KafkaPublishSpec;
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
    private final KafkaReliableMessageOperations kafkaReliableMessageOperations;
    private final KafkaNativeAccess kafkaNativeAccess;
    private final ObjectMapper objectMapper;

    public ProducerSampleController(ReliableMessageGateway reliableMessageGateway,
                                    KafkaReliableMessageOperations kafkaReliableMessageOperations,
                                    KafkaNativeAccess kafkaNativeAccess,
                                    ObjectMapper objectMapper) {
        this.reliableMessageGateway = reliableMessageGateway;
        this.kafkaReliableMessageOperations = kafkaReliableMessageOperations;
        this.kafkaNativeAccess = kafkaNativeAccess;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("module", "quick-start-boot-reliable-message-kafka-producer-sample", "status", "UP");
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

    @PostMapping("/send/retry-then-park")
    public ReliableMessageSendResult sendRetryThenPark(@RequestBody ProducerSampleRequest request) {
        return reliableMessageGateway.sendSync("retryThenPark", request.orderNo(), request);
    }

    @PostMapping("/send/expert/order-paid")
    public ReliableMessageSendResult sendExpertOrderPaid(@RequestBody ProducerSampleRequest request) {
        return kafkaReliableMessageOperations.sendSync(KafkaPublishSpec.<ProducerSampleRequest>builder()
                .topic("reliable-message-demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("producer-sample")
                .build());
    }

    @PostMapping("/send/expert/order-paid-timeout")
    public ReliableMessageSendResult sendExpertOrderPaidWithTimeout(@RequestBody ProducerSampleRequest request) {
        return kafkaReliableMessageOperations.sendSync(KafkaPublishSpec.<ProducerSampleRequest>builder()
                .topic("reliable-message-demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("producer-sample")
                .header("x-producer-mode", "expert")
                .timeout(Duration.ofSeconds(3))
                .build());
    }

    @PostMapping("/send/expert/order-paid-partition")
    public ReliableMessageSendResult sendExpertOrderPaidWithPartition(@RequestBody ProducerSampleRequest request) {
        return kafkaReliableMessageOperations.sendSync(KafkaPublishSpec.<ProducerSampleRequest>builder()
                .topic("reliable-message-demo-order-paid")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey(request.orderNo())
                .payload(request)
                .sourceSystem("producer-sample")
                // Kafka expert API 的显式分区能力：只有需要强制路由到固定分区时才建议使用。
                .partition(0)
                .build());
    }

    @PostMapping("/send/native/raw")
    public Map<String, Object> sendNativeRaw(@RequestBody ProducerSampleRequest request) throws Exception {
        org.springframework.kafka.support.SendResult<String, String> sendResult = kafkaNativeAccess.kafkaTemplate()
                .orElseThrow(() -> new IllegalStateException("当前 starter 未暴露 KafkaTemplate"))
                .send("reliable-message-demo-native-raw", request.orderNo(), objectMapper.writeValueAsString(request))
                .get(3, TimeUnit.SECONDS);
        return Map.of(
                "success", true,
                "mode", "native",
                "topic", sendResult.getRecordMetadata().topic(),
                "partition", sendResult.getRecordMetadata().partition(),
                "offset", sendResult.getRecordMetadata().offset()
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
