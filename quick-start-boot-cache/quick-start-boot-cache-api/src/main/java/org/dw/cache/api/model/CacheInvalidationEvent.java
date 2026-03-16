package org.dw.cache.api.model;

/**
 * 缓存失效事件。
 */
public record CacheInvalidationEvent(String sourceId, String cacheName, String storageKey) {
}
