package org.dw.cache.api.model;

import java.time.Duration;

/**
 * 缓存存储读取结果。
 * <p>
 * 通过独立的命中标记区分未命中和命中空值，避免空值缓存语义丢失。
 */
public record CacheStoreResult(boolean hit, CacheEntry entry, Duration remainingTtl) {

    public CacheStoreResult {
        if (hit && entry == null) {
            throw new IllegalArgumentException("缓存命中时条目不能为空");
        }
        if (!hit && (entry != null || remainingTtl != null)) {
            throw new IllegalArgumentException("缓存未命中时不能携带条目或剩余有效期");
        }
    }

    public static CacheStoreResult miss() {
        return new CacheStoreResult(false, null, null);
    }

    public static CacheStoreResult hit(CacheEntry entry, Duration remainingTtl) {
        return new CacheStoreResult(true, entry, remainingTtl);
    }
}
