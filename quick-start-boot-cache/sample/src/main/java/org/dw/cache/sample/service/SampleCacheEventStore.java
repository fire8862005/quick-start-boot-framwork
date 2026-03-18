package org.dw.cache.sample.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.cache.api.model.QuickCacheEvent;
import org.springframework.stereotype.Component;

/**
 * 示例缓存事件记录器。
 * <p>
 * 仅保留最近一小段事件，方便通过 HTTP 查看 sample 运行轨迹。
 */
@Component
public class SampleCacheEventStore {

    private static final int MAX_EVENTS = 30;

    private final CopyOnWriteArrayList<Map<String, Object>> recentEvents = new CopyOnWriteArrayList<>();

    public void record(QuickCacheEvent event) {
        recentEvents.add(Map.of(
                "type", event.type().name(),
                "cacheKey", event.cacheKey() == null ? "" : event.cacheKey().toStorageKey(),
                "policy", event.policyName() == null ? "" : event.policyName(),
                "store", event.storeName() == null ? "" : event.storeName(),
                "detail", event.detail() == null ? "" : event.detail(),
                "failure", event.failure() == null ? "" : event.failure().getMessage()));
        while (recentEvents.size() > MAX_EVENTS) {
            recentEvents.remove(0);
        }
    }

    public List<Map<String, Object>> snapshot() {
        return List.copyOf(recentEvents);
    }

    public void clear() {
        recentEvents.clear();
    }
}
