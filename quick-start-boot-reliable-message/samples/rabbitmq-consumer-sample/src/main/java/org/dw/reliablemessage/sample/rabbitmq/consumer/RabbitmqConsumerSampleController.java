package org.dw.reliablemessage.sample.rabbitmq.consumer;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RabbitMQ 消费者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/rabbitmq/consumer")
public class RabbitmqConsumerSampleController {

    private final RabbitmqConsumerSampleStateStore stateStore;

    public RabbitmqConsumerSampleController(RabbitmqConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "module", "quick-start-boot-reliable-message-rabbitmq-consumer-sample",
                "status", "UP",
                "events", stateStore.events()
        );
    }
}
