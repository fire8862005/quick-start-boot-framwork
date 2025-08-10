package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import org.dw.cache.core.CacheFacade;
import org.dw.cache.core.NullValue;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.spi.CacheKeyGenerator;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

/**
 * 两级读写路径：先查 L1，miss 则回源 L2；写入同时刷 L1 与 L2。
 * Phase 5/6：加入空值占位、TTL 抖动与 L1 失效同步发布。
 */
public class TwoLevelCacheFacade implements CacheFacade {

    private final TwoLevelCacheManager manager;
    private final CacheKeyGenerator keyGenerator;
    private final double ttlJitterPercent;
    private final Duration nullTtl;
    private final String invalidationTopic;
    private final RedissonClient redissonClient;
    private final Random random = new Random();

    public TwoLevelCacheFacade(TwoLevelCacheManager manager,
                               CacheKeyGenerator keyGenerator,
                               double ttlJitterPercent,
                               Duration nullTtl,
                               String invalidationTopic,
                               RedissonClient redissonClient) {
        this.manager = manager;
        this.keyGenerator = keyGenerator;
        this.ttlJitterPercent = ttlJitterPercent;
        this.nullTtl = nullTtl;
        this.invalidationTopic = invalidationTopic;
        this.redissonClient = redissonClient;
    }

    @Override
    public <T> Optional<T> get(String namespace, String entity, String id, String version, Map<String, Object> attrs, Class<T> type) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        // L1
        Optional<T> l1 = manager.level1().get(key, type);
        if (l1.isPresent()) {
            return l1;
        }
        // L2
        Optional<T> l2 = manager.level2().get(key, type);
        l2.ifPresent(v -> manager.level1().put(key, v, null));
        return l2;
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

