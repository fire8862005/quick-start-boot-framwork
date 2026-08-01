package org.dw.reliablemessage.sample.rabbitmq.consumer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * RabbitMQ 消费者示例状态缓存。
 */
@Component
public class RabbitmqConsumerSampleStateStore {

    private final List<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> events() {
        return List.copyOf(events);
    }

}
