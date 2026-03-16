package org.dw.cache.core.metadata;

import org.dw.cache.api.model.CacheKey;

/**
 * 缓存操作运行时解析结果。
 */
public record ResolvedCacheOperation(
        CacheOperationDescriptor descriptor,
        String resourceName,
        CacheKey cacheKey,
        String policyName,
        CacheOperationDescriptor.ReturnStyle returnStyle,
        Class<?> valueType,
        boolean conditionMatched,
        boolean refreshSuggested
) {
}
