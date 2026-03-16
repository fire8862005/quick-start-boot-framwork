package org.dw.cache.store.redisson;

import org.dw.cache.api.port.CacheVersionService;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;

/**
 * 基于 Redisson 的缓存版本服务。
 */
public class RedissonCacheVersionService implements CacheVersionService {

    private final RedissonClient redissonClient;

    public RedissonCacheVersionService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public String currentVersion(String cacheName, String entryKey) {
        RAtomicLong atomicLong = redissonClient.getAtomicLong("quick-cache:version:" + cacheName + ":" + entryKey);
        long current = atomicLong.get();
        return current <= 0 ? "" : String.valueOf(current);
    }

    @Override
    public String nextVersion(String cacheName, String entryKey) {
        RAtomicLong atomicLong = redissonClient.getAtomicLong("quick-cache:version:" + cacheName + ":" + entryKey);
        return String.valueOf(atomicLong.incrementAndGet());
    }
}
