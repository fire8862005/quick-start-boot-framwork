package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.CacheStore;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;

/**
 * 基于 Redisson 的远程缓存存储。
 * <p>
 * 作为 L2 远程层实现，除了存取值本身，还负责把 Redis 剩余 TTL 准确反馈给上层协调器。
 */
public class RedissonCacheStore implements CacheStore {

    private final RedissonClient redissonClient;
    private final CacheCodec cacheCodec;

    public RedissonCacheStore(RedissonClient redissonClient, CacheCodec cacheCodec) {
        this.redissonClient = redissonClient;
        this.cacheCodec = cacheCodec;
    }

    @Override
    public String storeName() {
        return "redisson";
    }

    @Override
    public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
        RBucket<byte[]> bucket = redissonClient.getBucket(storageKey);
        byte[] bytes = bucket.get();
        if (bytes == null) {
            return Optional.empty();
        }
        // remainTimeToLive 的结果会被上层用于“远程命中回填本地时保持 TTL 一致”。
        long ttlMillis = bucket.remainTimeToLive();
        Duration remainingTtl = ttlMillis > 0 ? Duration.ofMillis(ttlMillis) : null;
        return Optional.of(new CacheStoreValue(cacheCodec.decode(bytes, valueType), remainingTtl));
    }

    @Override
    public void put(String storageKey, CacheEntry entry, Duration ttl) {
        RBucket<byte[]> bucket = redissonClient.getBucket(storageKey);
        byte[] bytes = cacheCodec.encode(entry);
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            bucket.set(bytes);
            return;
        }
        bucket.set(bytes, ttl);
    }

    @Override
    public void evict(String storageKey) {
        redissonClient.getBucket(storageKey).delete();
    }
}
