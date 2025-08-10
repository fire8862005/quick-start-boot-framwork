package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.core.CacheClient;
import org.dw.cache.spi.CacheSerializer;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;

/**
 * 基于 Redisson 的实现，统一通过 CacheSerializer 序列化。
 */
public class RedisCacheClient implements CacheClient {

    private final RedissonClient redissonClient;
    private final CacheSerializer serializer;

    public RedisCacheClient(RedissonClient redissonClient, CacheSerializer serializer) {
        this.redissonClient = redissonClient;
        this.serializer = serializer;
    }

    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        RBucket<byte[]> bucket = redissonClient.getBucket(key);
        byte[] bytes = bucket.get();
        if (bytes == null) {
            return Optional.empty();
        }
        try {
            T value = serializer.deserialize(bytes, type);
            return Optional.ofNullable(value);
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    @Override
    public <T> void put(String key, T value, Duration ttl) {
        RBucket<byte[]> bucket = redissonClient.getBucket(key);
        if (value == null) {
            bucket.delete();
            return;
        }
        byte[] bytes = (value instanceof byte[]) ? (byte[]) value : serializer.serialize(value);
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            bucket.set(bytes);
        } else {
            bucket.set(bytes, ttl);
        }
    }

    @Override
    public void evict(String key) {
        redissonClient.getBucket(key).delete();
    }
}

