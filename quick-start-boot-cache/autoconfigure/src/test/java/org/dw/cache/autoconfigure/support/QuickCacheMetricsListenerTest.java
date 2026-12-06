package org.dw.cache.autoconfigure.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.core.CacheEventStages;
import org.junit.jupiter.api.Test;

/**
 * B1 & B2 回归测试：复合结构键避免冒号碰撞，以及受控低基数 stage 标签区分写入/删除/失效广播失败。
 */
class QuickCacheMetricsListenerTest {

    @Test
    void shouldNotCollideWhenCacheNameAndStoreNameContainColons() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        QuickCacheMetricsListener listener = new QuickCacheMetricsListener(registry);

        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.PUT, new CacheKey("a:b", "1"), "default",
                "c", CacheEventStages.REMOTE_WRITE, null));
        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.PUT, new CacheKey("a", "1"), "default",
                "b:c", CacheEventStages.REMOTE_WRITE, null));
        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.PUT, new CacheKey("a", "2"), "default",
                "b:c", CacheEventStages.REMOTE_WRITE, null));

        assertThat(registry.find("quick.cache.events")
            .tag("type", "put")
            .tag("cache", "a:b")
            .tag("store", "c")
            .tag("stage", "remote-write")
            .counter()
            .count()).isEqualTo(1.0);
        assertThat(registry.find("quick.cache.events")
            .tag("type", "put")
            .tag("cache", "a")
            .tag("store", "b:c")
            .tag("stage", "remote-write")
            .counter()
            .count()).isEqualTo(2.0);
    }

    @Test
    void shouldTagFailureStageWithBoundedLowCardinalityValues() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        QuickCacheMetricsListener listener = new QuickCacheMetricsListener(registry);
        CacheKey key = new CacheKey("orders", "42");

        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.FAILURE, key, "cluster", null,
                CacheEventStages.WRITE, new IllegalStateException("write-fail")));
        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.FAILURE, key, "cluster", null,
                CacheEventStages.EVICT, new IllegalStateException("evict-fail")));
        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.FAILURE, key, "cluster", null,
                CacheEventStages.INVALIDATE, new IllegalStateException("invalidate-fail")));
        listener.onQuickCacheEvent(new QuickCacheEvent(QuickCacheEventType.FAILURE, key, "cluster", null,
                "unbounded-user-error-detail:order-42", new IllegalStateException("dynamic-detail")));

        assertThat(registry.find("quick.cache.events")
            .tag("type", "failure")
            .tag("cache", "orders")
            .tag("store", "none")
            .tag("stage", "write")
            .counter()
            .count()).isEqualTo(1.0);
        assertThat(registry.find("quick.cache.events")
            .tag("type", "failure")
            .tag("cache", "orders")
            .tag("store", "none")
            .tag("stage", "evict")
            .counter()
            .count()).isEqualTo(1.0);
        assertThat(registry.find("quick.cache.events")
            .tag("type", "failure")
            .tag("cache", "orders")
            .tag("store", "none")
            .tag("stage", "invalidate")
            .counter()
            .count()).isEqualTo(1.0);
        assertThat(registry.find("quick.cache.events")
            .tag("type", "failure")
            .tag("cache", "orders")
            .tag("store", "none")
            .tag("stage", "other")
            .counter()
            .count()).isEqualTo(1.0);
    }

}
