package org.dw.cache.core;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;

/**
 * 统一缓存条目构造纯函数，供 Sync / Async / Reactive 共享。
 */
public final class CacheEntryFactory {

    private CacheEntryFactory() {
    }

    public static CacheEntry create(Object value, CachePolicyDefinition policy, long nowMillis) {
        CacheEntry base = value == null ? CacheEntry.nullValue(nowMillis) : CacheEntry.of(value, nowMillis);
        Duration logicalExpireAfter = policy.getLogicalExpireAfter();
        if (logicalExpireAfter == null || logicalExpireAfter.isZero() || logicalExpireAfter.isNegative()) {
            return base;
        }
        return base.withLogicalExpiry(nowMillis + logicalExpireAfter.toMillis());
    }

}
