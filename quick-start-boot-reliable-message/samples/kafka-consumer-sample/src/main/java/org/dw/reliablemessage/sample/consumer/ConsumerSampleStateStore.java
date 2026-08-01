package org.dw.reliablemessage.sample.consumer;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

/**
 * 消费者示例状态缓存。
 */
@Component
public class ConsumerSampleStateStore {

    private final List<String> events = new CopyOnWriteArrayList<>();

    private final ConcurrentHashMap<String, AtomicInteger> attempts = new ConcurrentHashMap<>();

    public void add(String event) {
        events.add(event);
    }

    /**
     * 记录同一业务键在某个演示场景下第几次进入 listener，便于从 health 接口直观看到 retry 次数。
     */
    public int nextAttempt(String scenario, String businessKey) {
        String key = scenario + ":" + businessKey;
        return attempts.computeIfAbsent(key, unused -> new AtomicInteger()).incrementAndGet();
    }

    public List<String> events() {
        return List.copyOf(events);
    }

}
