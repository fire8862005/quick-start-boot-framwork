package org.dw.cache.api.model;

/**
 * 写缓存请求。
 *
 * @param <T> 值类型
 */
public record QuickCachePutRequest<T>(CacheKey cacheKey, String policyName, T value) {
}
