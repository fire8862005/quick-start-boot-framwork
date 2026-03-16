package org.dw.cache.api.model;

import java.util.Map;

/**
 * 缓存失败上下文。
 */
public record CacheFailure(
        QuickCacheOperationType operationType,
        CacheKey cacheKey,
        String policyName,
        String stage,
        Throwable cause,
        boolean recoverable,
        Map<String, Object> context
) {
}
