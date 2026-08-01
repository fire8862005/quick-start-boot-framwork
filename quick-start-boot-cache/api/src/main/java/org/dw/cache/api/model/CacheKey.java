package org.dw.cache.api.model;

import java.util.Objects;

/**
 * 逻辑缓存键。
 */
public record CacheKey(String cacheName, String entryKey) {

    public CacheKey {
        Objects.requireNonNull(cacheName, "缓存名称不能为空");
        Objects.requireNonNull(entryKey, "缓存条目键不能为空");
        if (cacheName.isBlank()) {
            throw new IllegalArgumentException("缓存名称不能为空白");
        }
        if (entryKey.isBlank()) {
            throw new IllegalArgumentException("缓存条目键不能为空白");
        }
    }

    public String toStorageKey() {
        return "quick-cache:data:" + cacheName + ":" + entryKey;
    }

    public String toLeaseKey() {
        return "quick-cache:lease:" + cacheName + ":" + entryKey;
    }
}
