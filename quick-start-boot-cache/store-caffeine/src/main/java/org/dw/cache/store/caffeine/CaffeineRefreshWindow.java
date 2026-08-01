package org.dw.cache.store.caffeine;

import java.time.Duration;

import org.dw.cache.api.port.CacheRefreshWindow;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;

/**
 * 使用有界 Caffeine 缓存维护刷新冷却窗口。
 */
public final class CaffeineRefreshWindow implements CacheRefreshWindow {

    private final Cache<String, RefreshSlot> windows;

    public CaffeineRefreshWindow(long maximumSize) {
        if (maximumSize <= 0) {
            throw new IllegalArgumentException("刷新窗口容量必须大于零");
        }
        windows = Caffeine.newBuilder().maximumSize(maximumSize).expireAfter(new RefreshExpiry()).build();
    }

    @Override
    public boolean tryOpen(String storageKey, Duration cooldown) {
        if (cooldown == null || cooldown.isZero() || cooldown.isNegative()) {
            throw new IllegalArgumentException("刷新冷却时间必须大于零");
        }
        return windows.asMap().putIfAbsent(storageKey, new RefreshSlot(cooldown.toNanos())) == null;
    }

    /** 强制执行待处理的过期和容量维护，供指标采样与基准验证使用。 */
    public void cleanUp() {
        windows.cleanUp();
    }

    /** 返回当前刷新窗口的近似条目数。 */
    public long estimatedSize() {
        return windows.estimatedSize();
    }

    private record RefreshSlot(long durationNanos) {
    }

    private static final class RefreshExpiry implements Expiry<String, RefreshSlot> {

        @Override
        public long expireAfterCreate(String key, RefreshSlot value, long currentTime) {
            return value.durationNanos();
        }

        @Override
        public long expireAfterUpdate(String key, RefreshSlot value, long currentTime, long currentDuration) {
            return value.durationNanos();
        }

        @Override
        public long expireAfterRead(String key, RefreshSlot value, long currentTime, long currentDuration) {
            return currentDuration;
        }

    }

}
