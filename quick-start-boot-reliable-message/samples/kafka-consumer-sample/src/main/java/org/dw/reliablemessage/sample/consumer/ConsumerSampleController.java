package org.dw.reliablemessage.sample.consumer;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者示例控制器。
 */
@RestController
@RequestMapping("/reliable-message/sample/consumer")
public class ConsumerSampleController {

    private final ConsumerSampleStateStore stateStore;

    public ConsumerSampleController(ConsumerSampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "module", "quick-start-boot-reliable-message-kafka-consumer-sample",
                "status", "UP",
                "events", stateStore.events()
        );
    }
}
