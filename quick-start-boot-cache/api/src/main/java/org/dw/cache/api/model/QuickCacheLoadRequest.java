package org.dw.cache.api.model;

/**
 * 读透缓存请求。
 *
 * @param <T> 值类型
 */
public record QuickCacheLoadRequest<T>(CacheKey cacheKey, String policyName, CacheValueType<T> valueType) {
}
