package org.dw.cache.core.support;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.port.CacheRefreshWindow;

/**
 * 无 Caffeine 依赖时的有界内存刷新冷却窗口兜底实现。
 */
public final class InMemoryRefreshWindow implements CacheRefreshWindow {

    private final ConcurrentHashMap<String, Long> cooldowns = new ConcurrentHashMap<>();

    private final int maximumSize;

    public InMemoryRefreshWindow(int maximumSize) {
        this.maximumSize = Math.max(1, maximumSize);
    }

    @Override
    public boolean tryOpen(String key, Duration cooldown) {
        long now = System.nanoTime();
        long expireAt = now + Math.max(1L, cooldown.toNanos());
        if (cooldowns.size() >= maximumSize) {
            evictExpired(now);
        }
        AtomicBoolean acquired = new AtomicBoolean(false);
        cooldowns.compute(key, (ignored, current) -> {
            if (current == null || current <= now) {
                acquired.set(true);
                return expireAt;
            }
            return current;
        });
        return acquired.get();
    }

    private void evictExpired(long now) {
        for (Map.Entry<String, Long> entry : cooldowns.entrySet()) {
            if (entry.getValue() <= now) {
                cooldowns.remove(entry.getKey(), entry.getValue());
            }
        }
        if (cooldowns.size() >= maximumSize) {
            cooldowns.clear();
        }
    }

}
