package org.dw.reliablemessage.sample.rocketmq.aggregate;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * RocketMQ 收发一体示例状态缓存。
 */
@Component
public class RocketmqAggregateSampleStateStore {

    private final List<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> snapshot() {
        return List.copyOf(events);
    }

}
