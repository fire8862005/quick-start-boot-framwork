package org.dw.cache.api.model;

/**
 * 读取缓存请求。
 *
 * @param <T> 值类型
 */
public record QuickCacheGetRequest<T>(CacheKey cacheKey, String policyName, CacheValueType<T> valueType) {
}
