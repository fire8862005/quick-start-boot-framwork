package org.dw.cache.core;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;

/**
 * 统一缓存物理 TTL 解析纯函数，供 Sync / Async / Reactive 共享。
 */
public final class CacheTtlResolver {

    private CacheTtlResolver() {
    }

    public static Duration resolve(CacheEntry entry, CachePolicyDefinition policy) {
        return entry.isNullValue() ? policy.getNullValueTimeToLive() : policy.getTimeToLive();
    }

    public static Duration resolve(Object value, CachePolicyDefinition policy) {
        return value == null ? policy.getNullValueTimeToLive() : policy.getTimeToLive();
    }

}
