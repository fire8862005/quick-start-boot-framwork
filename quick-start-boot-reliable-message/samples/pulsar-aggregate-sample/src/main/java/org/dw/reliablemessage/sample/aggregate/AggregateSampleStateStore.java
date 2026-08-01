package org.dw.reliablemessage.sample.aggregate;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/**
 * Pulsar 收发一体示例状态存储。
 */
@Component
public class AggregateSampleStateStore {

    private final CopyOnWriteArrayList<String> events = new CopyOnWriteArrayList<>();

    public void add(String event) {
        events.add(event);
    }

    public List<String> snapshot() {
        return List.copyOf(events);
    }

}
