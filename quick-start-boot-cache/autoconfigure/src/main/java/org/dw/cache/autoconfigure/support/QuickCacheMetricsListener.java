package org.dw.cache.autoconfigure.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.dw.cache.api.model.QuickCacheEvent;
import org.springframework.context.event.EventListener;

/**
 * QuickCache 指标监听器。
 */
public class QuickCacheMetricsListener {

    private final MeterRegistry meterRegistry;

    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    public QuickCacheMetricsListener(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @EventListener
    public void onQuickCacheEvent(QuickCacheEvent event) {
        String cacheName = event.cacheKey() == null ? "unknown" : event.cacheKey().cacheName();
        String store = event.storeName() == null ? "none" : event.storeName();
        String key = event.type().name() + ":" + cacheName + ":" + store;
        counters
            .computeIfAbsent(key,
                    ignored -> Counter.builder("quick.cache.events")
                        .tag("type", event.type().name().toLowerCase())
                        .tag("cache", cacheName)
                        .tag("store", store)
                        .register(meterRegistry))
            .increment();
    }

}
