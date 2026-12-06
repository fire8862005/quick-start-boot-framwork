package org.dw.cache.autoconfigure.support;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.core.CacheEventStages;
import org.springframework.context.event.EventListener;

/**
 * QuickCache 指标监听器。
 */
public class QuickCacheMetricsListener {

    private static final Set<String> KNOWN_STAGES = Set.of(CacheEventStages.LOCAL_READ, CacheEventStages.REMOTE_READ,
            CacheEventStages.LOCAL_BACKFILL, CacheEventStages.LOAD, CacheEventStages.REMOTE_WRITE,
            CacheEventStages.LOCAL_WRITE, CacheEventStages.INVALIDATE, CacheEventStages.LEASE, CacheEventStages.REFRESH,
            CacheEventStages.READ, CacheEventStages.WRITE, CacheEventStages.EVICT);

    private final MeterRegistry meterRegistry;

    private final Map<EventMetricKey, Counter> counters = new ConcurrentHashMap<>();

    public QuickCacheMetricsListener(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @EventListener
    public void onQuickCacheEvent(QuickCacheEvent event) {
        String cacheName = event.cacheKey() == null ? "unknown" : event.cacheKey().cacheName();
        String store = event.storeName() == null ? "none" : event.storeName();
        String stage = normalizeStage(event.detail());
        EventMetricKey key = new EventMetricKey(event.type(), cacheName, store, stage);
        counters
            .computeIfAbsent(key,
                    ignored -> Counter.builder("quick.cache.events")
                        .tag("type", event.type().name().toLowerCase())
                        .tag("cache", cacheName)
                        .tag("store", store)
                        .tag("stage", stage)
                        .register(meterRegistry))
            .increment();
    }

    static String normalizeStage(String detail) {
        if (detail == null || detail.isBlank()) {
            return "none";
        }
        return KNOWN_STAGES.contains(detail) ? detail : "other";
    }

    private record EventMetricKey(QuickCacheEventType type, String cacheName, String store, String stage) {
    }

}
