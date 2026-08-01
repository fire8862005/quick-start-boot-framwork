package org.dw.cache.store.caffeine;

import java.time.Duration;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.LocalCacheStore;

/**
 * 基于 Caffeine 的本地缓存存储。
 * <p>
 * 这是 QuickCache 默认的 L1 本地层实现，重点是支持“每个键自己的动态 TTL”。
 */
public class CaffeineCacheStore implements LocalCacheStore {

    private final Cache<String, StoredCacheEntry> cache;

    private final Duration defaultTtl;

    public CaffeineCacheStore(long maximumSize, Duration defaultTtl) {
        this.defaultTtl = defaultTtl;
        this.cache = Caffeine.newBuilder()
            .maximumSize(Math.max(1L, maximumSize))
            .recordStats()
            .expireAfter(new Expiry<String, StoredCacheEntry>() {
                @Override
                public long expireAfterCreate(String key, StoredCacheEntry value, long currentTime) {
                    return value.ttlNanos();
                }

                @Override
                public long expireAfterUpdate(String key, StoredCacheEntry value, long currentTime,
                        long currentDuration) {
                    return value.ttlNanos();
                }

                @Override
                public long expireAfterRead(String key, StoredCacheEntry value, long currentTime,
                        long currentDuration) {
                    return currentDuration;
                }
            })
            .build();
    }

    @Override
    public String storeName() {
        return "caffeine";
    }

    @Override
    public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
        StoredCacheEntry entry = cache.getIfPresent(storageKey);
        if (entry == null) {
            return CacheStoreResult.miss();
        }
        long remainingNanos = entry.expireAtNanos() - System.nanoTime();
        if (remainingNanos <= 0) {
            // 读到过期条目时主动移除，避免后续还命中过期值。
            cache.invalidate(storageKey);
            return CacheStoreResult.miss();
        }
        return CacheStoreResult.hit(entry.entry(), Duration.ofNanos(remainingNanos));
    }

    @Override
    public void put(String storageKey, CacheEntry entry, Duration ttl) {
        Duration finalTtl = resolveTtl(ttl);
        long ttlNanos = finalTtl.toNanos();
        cache.put(storageKey, new StoredCacheEntry(entry, ttlNanos, System.nanoTime() + ttlNanos));
    }

    @Override
    public void evict(String storageKey) {
        cache.invalidate(storageKey);
    }

    private Duration resolveTtl(Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            // 如果上游没给有效 TTL，就回退到 provider 级默认 TTL。
            return defaultTtl;
        }
        return ttl;
    }

    public com.github.benmanes.caffeine.cache.stats.CacheStats stats() {
        return cache.stats();
    }

    public long estimatedSize() {
        return cache.estimatedSize();
    }

    private record StoredCacheEntry(CacheEntry entry, long ttlNanos, long expireAtNanos) {
    }

}
