package org.dw.cache.api.model;

/**
 * 删除缓存请求。
 */
public record QuickCacheEvictRequest(CacheKey cacheKey, String policyName) {
}
