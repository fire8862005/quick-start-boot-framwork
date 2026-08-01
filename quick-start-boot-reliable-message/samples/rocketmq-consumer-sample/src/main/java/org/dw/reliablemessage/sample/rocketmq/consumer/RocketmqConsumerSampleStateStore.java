package org.dw.reliablemessage.sample.rocketmq.consumer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * RocketMQ 消费者示例状态缓存。
 */
@Component
public class RocketmqConsumerSampleStateStore {

    private final List<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> events() {
        return List.copyOf(events);
    }

}
