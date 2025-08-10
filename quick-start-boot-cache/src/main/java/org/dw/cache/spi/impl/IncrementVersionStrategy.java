package org.dw.cache.spi.impl;

import org.dw.cache.spi.CacheVersionStrategy;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;

public class IncrementVersionStrategy implements CacheVersionStrategy {

    private final RedissonClient redissonClient;

    public IncrementVersionStrategy(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public String nextVersion(String namespace, String entity, String id) {
        String key = String.join(":", "ver", namespace, entity, id);
        RAtomicLong counter = redissonClient.getAtomicLong(key);
        long v = counter.incrementAndGet();
        return String.valueOf(v);
    }
}

