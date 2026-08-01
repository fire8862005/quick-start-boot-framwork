package org.dw.reliablemessage.sample.rabbitmq.aggregate;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * RabbitMQ 收发一体示例状态缓存。
 */
@Component
public class RabbitmqAggregateSampleStateStore {

    private final List<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> snapshot() {
        return List.copyOf(events);
    }

}
