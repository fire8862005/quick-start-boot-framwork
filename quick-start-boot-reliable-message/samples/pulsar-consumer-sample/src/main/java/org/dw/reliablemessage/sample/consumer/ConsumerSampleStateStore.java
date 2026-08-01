package org.dw.reliablemessage.sample.consumer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * Pulsar 消费者示例状态存储。
 */
@Component
public class ConsumerSampleStateStore {

    private final CopyOnWriteArrayList<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> events() {
        return List.copyOf(events);
    }

}
