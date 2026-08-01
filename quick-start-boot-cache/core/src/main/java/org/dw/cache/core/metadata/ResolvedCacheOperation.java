package org.dw.cache.core.metadata;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheValueType;

/**
 * 缓存操作运行时解析结果。
 */
public record ResolvedCacheOperation(CacheOperationDescriptor descriptor, String resourceName, CacheKey cacheKey,
        String policyName, CacheOperationDescriptor.ReturnStyle returnStyle, CacheValueType<?> valueType,
        boolean conditionMatched, boolean refreshSuggested) {
}
