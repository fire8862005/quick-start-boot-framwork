package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheLockToken;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

/**
 * 基于 Redisson 的分布式锁服务。
 */
public class RedissonCacheLockService implements CacheLockService {

    private final RedissonClient redissonClient;

    public RedissonCacheLockService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public Optional<CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
        RLock lock = redissonClient.getLock("quick-cache:lock:" + key);
        try {
            boolean locked = lock.tryLock(waitTime.toMillis(), leaseTime.toMillis(), TimeUnit.MILLISECONDS);
            if (!locked) {
                return Optional.empty();
            }
            return Optional.of(() -> {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            });
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
