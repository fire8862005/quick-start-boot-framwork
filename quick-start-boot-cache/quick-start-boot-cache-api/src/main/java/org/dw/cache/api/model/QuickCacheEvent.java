package org.dw.cache.api.model;

/**
 * 缓存运行事件。
 */
public record QuickCacheEvent(
        QuickCacheEventType type,
        CacheKey cacheKey,
        String policyName,
        String storeName,
        String detail,
        Throwable failure
) {
}
