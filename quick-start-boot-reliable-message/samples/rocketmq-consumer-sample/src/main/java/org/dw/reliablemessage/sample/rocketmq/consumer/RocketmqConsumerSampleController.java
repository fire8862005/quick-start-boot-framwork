package org.dw.reliablemessage.sample.rocketmq.consumer;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RocketMQ 消费者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/rocketmq/consumer")
public class RocketmqConsumerSampleController {

    private final RocketmqConsumerSampleStateStore stateStore;

    public RocketmqConsumerSampleController(RocketmqConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "module", "quick-start-boot-reliable-message-rocketmq-consumer-sample",
                "status", "UP",
                "events", stateStore.events()
        );
    }
}
