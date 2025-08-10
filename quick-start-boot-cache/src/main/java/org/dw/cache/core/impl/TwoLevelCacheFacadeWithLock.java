package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import org.dw.cache.core.CacheFacade;
import org.dw.cache.core.NullValue;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.spi.CacheBloomFilter;
import org.dw.cache.spi.CacheKeyGenerator;
import org.redisson.api.RLock;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

/**
 * 带互斥锁与布隆过滤的门面实现。
 */
public class TwoLevelCacheFacadeWithLock implements CacheFacade {

    private final TwoLevelCacheManager manager;
    private final CacheKeyGenerator keyGenerator;
    private final double ttlJitterPercent;
    private final Duration nullTtl;
    private final String invalidationTopic;
    private final RedissonClient redissonClient;
    private final CacheBloomFilter bloomFilter;
    private final Duration lockWaitTime;
    private final Duration lockLeaseTime;
    private final Random random = new Random();

    public TwoLevelCacheFacadeWithLock(TwoLevelCacheManager manager,
                                       CacheKeyGenerator keyGenerator,
                                       double ttlJitterPercent,
                                       Duration nullTtl,
                                       String invalidationTopic,
                                       RedissonClient redissonClient,
                                       CacheBloomFilter bloomFilter,
                                       Duration lockWaitTime,
                                       Duration lockLeaseTime) {
        this.manager = manager;
        this.keyGenerator = keyGenerator;
        this.ttlJitterPercent = ttlJitterPercent;
        this.nullTtl = nullTtl;
        this.invalidationTopic = invalidationTopic;
        this.redissonClient = redissonClient;
        this.bloomFilter = bloomFilter;
        this.lockWaitTime = lockWaitTime;
        this.lockLeaseTime = lockLeaseTime;
    }

    @Override
    public <T> Optional<T> get(String namespace, String entity, String id, String version, Map<String, Object> attrs, Class<T> type) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);

        // 布隆过滤，避免回源无意义请求（仅针对 nullValue 未知的 key 生效）
        if (bloomFilter != null && !bloomFilter.mightContain(key)) {
            return Optional.empty();
        }

        // L1
        Optional<T> l1 = manager.level1().get(key, type);
        if (l1.isPresent()) return l1;

        // L2
        Optional<T> l2 = manager.level2().get(key, type);
        if (l2.isPresent()) {
            manager.level1().put(key, l2.get(), null);
            return l2;
        }

        // 互斥锁，避免击穿
        String lockName = "lock:" + key;
        RLock lock = redissonClient.getLock(lockName);
        try {
            boolean locked = lock.tryLock(lockWaitTime.toMillis(), lockLeaseTime.toMillis(), TimeUnit.MILLISECONDS);
            if (!locked) {
                // 等待失败，退避：直接再查一次 L2
                return manager.level2().get(key, type);
            }
            // 二次检查
            Optional<T> l2b = manager.level2().get(key, type);
            if (l2b.isPresent()) {
                manager.level1().put(key, l2b.get(), null);
                return l2b;
            }
            // 由上层业务在 miss 时回源 DB 并通过 @CacheUpdateX 写回；此处返回 empty
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public <T> void put(String namespace, String entity, String id, String version, Map<String, Object> attrs, T value, Duration ttl) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        Duration finalTtl = addJitter(ttl);
        if (value == null) {
            manager.level2().put(key, (T) NullValue.INSTANCE, nullTtl);
            manager.level1().put(key, (T) NullValue.INSTANCE, null);
        } else {
            manager.level2().put(key, value, finalTtl);
            manager.level1().put(key, value, null);
            if (bloomFilter != null) bloomFilter.put(key);
        }
        publishInvalidation(key);
    }

    @Override
    public void evict(String namespace, String entity, String id, String version, Map<String, Object> attrs) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        manager.level2().evict(key);
        manager.level1().evict(key);
        publishInvalidation(key);
    }

    private Duration addJitter(Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative() || ttlJitterPercent <= 0) return ttl;
        double base = ttl.toMillis();
        double jitter = (random.nextDouble() * 2 - 1) * ttlJitterPercent; // [-p, +p]
        long millis = Math.max(1L, Math.round(base * (1 + jitter)));
        return Duration.ofMillis(millis);
    }

    private void publishInvalidation(String key) {
        if (redissonClient == null || invalidationTopic == null || invalidationTopic.isEmpty()) return;
        RTopic topic = redissonClient.getTopic(invalidationTopic);
        topic.publish(key);
    }
}

