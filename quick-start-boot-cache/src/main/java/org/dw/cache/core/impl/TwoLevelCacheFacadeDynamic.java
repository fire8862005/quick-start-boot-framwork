package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import org.dw.cache.config.rules.CacheRuleLocator;
import org.dw.cache.config.rules.CacheRuleLocator.EffectiveRule;
import org.dw.cache.core.CacheFacade;
import org.dw.cache.core.NullValue;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.metrics.CacheMetrics;
import org.dw.cache.spi.CacheBloomFilter;
import org.dw.cache.spi.CacheKeyGenerator;
import org.dw.cache.spi.CacheSerializer;
import org.dw.cache.writebehind.LocalWriteBehindQueue;
import org.dw.cache.writebehind.WriteBehindTask;
import org.redisson.api.RLock;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

import io.micrometer.core.instrument.Timer;

/**
 * 动态规则版门面：根据 namespace/entity 动态应用策略（抖动、空值、互斥锁、Topic）。
 */
public class TwoLevelCacheFacadeDynamic implements CacheFacade {

    private final TwoLevelCacheManager manager;
    private final CacheKeyGenerator keyGenerator;
    private final CacheRuleLocator ruleLocator;
    private final CacheBloomFilter bloomFilter;
    private final RedissonClient redissonClient;
    private final Random random = new Random();
    private final CacheMetrics metrics;
    private final LocalWriteBehindQueue writeBehindQueue;
    private final CacheSerializer serializer;

    public TwoLevelCacheFacadeDynamic(TwoLevelCacheManager manager,
                                      CacheKeyGenerator keyGenerator,
                                      CacheRuleLocator ruleLocator,
                                      CacheBloomFilter bloomFilter,
                                      RedissonClient redissonClient,
                                      CacheMetrics metrics,
                                      LocalWriteBehindQueue writeBehindQueue,
                                      CacheSerializer serializer) {
        this.manager = manager;
        this.keyGenerator = keyGenerator;
        this.ruleLocator = ruleLocator;
        this.bloomFilter = bloomFilter;
        this.redissonClient = redissonClient;
        this.metrics = metrics;
        this.writeBehindQueue = writeBehindQueue;
        this.serializer = serializer;
    }

    @Override
    public <T> Optional<T> get(String namespace, String entity, String id, String version, Map<String, Object> attrs, Class<T> type) {
        final EffectiveRule r = ruleLocator.resolve(namespace, entity);
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        Timer.Sample sample = metrics != null ? metrics.start() : null;

        if (r.l2Enabled && bloomFilter != null && !bloomFilter.mightContain(key)) {
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return Optional.empty();
        }

        Optional<T> l1 = manager.level1().get(key, type);
        if (l1.isPresent()) {
            if (metrics != null) metrics.recordHit("L1", namespace, entity);
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return l1;
        }
        if (metrics != null) metrics.recordMiss("L1", namespace, entity);

        if (r.l2Enabled) {
            Optional<T> l2 = manager.level2().get(key, type);
            if (l2.isPresent()) {
                manager.level1().put(key, l2.get(), null);
                if (metrics != null) metrics.recordHit("L2", namespace, entity);
                if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
                return l2;
            }
            if (metrics != null) metrics.recordMiss("L2", namespace, entity);
        } else {
            // L2 关闭
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return Optional.empty();
        }

        if (!r.breakdownLockEnabled || redissonClient == null) {
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return Optional.empty();
        }

        RLock lock = redissonClient.getLock("lock:" + key);
        try {
            boolean ok = lock.tryLock(r.lockWaitTime.toMillis(), r.lockLeaseTime.toMillis(), TimeUnit.MILLISECONDS);
            if (!ok) {
                return manager.level2().get(key, type);
            }
            Optional<T> re = manager.level2().get(key, type);
            re.ifPresent(v -> manager.level1().put(key, v, null));
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return re;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (metrics != null) metrics.stop(sample, "cache.get", namespace, entity);
            return Optional.empty();
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    @Override
    public <T> void put(String namespace, String entity, String id, String version, Map<String, Object> attrs, T value, Duration ttl) {
        final EffectiveRule r = ruleLocator.resolve(namespace, entity);
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        Duration finalTtl = addJitter(ttl, r.ttlJitterPercent);
        if (value == null) {
            if (r.l2Enabled) {
                if (r.writeStrategy == org.dw.cache.config.CacheWriteProperties.Strategy.BEHIND && writeBehindQueue != null && serializer != null) {
                    byte[] payload = serializer.serialize(NullValue.INSTANCE);
                    writeBehindQueue.offer(WriteBehindTask.put(key, payload, r.nullTtl));
                } else {
                    manager.level2().put(key, (T) NullValue.INSTANCE, r.nullTtl);
                }
            }
            manager.level1().put(key, (T) NullValue.INSTANCE, null);
        } else {
            if (r.l2Enabled) {
                if (r.writeStrategy == org.dw.cache.config.CacheWriteProperties.Strategy.BEHIND && writeBehindQueue != null && serializer != null) {
                    byte[] payload = serializer.serialize(value);
                    writeBehindQueue.offer(WriteBehindTask.put(key, payload, finalTtl));
                } else {
                    manager.level2().put(key, value, finalTtl);
                }
            }
            manager.level1().put(key, value, null);
            if (bloomFilter != null) bloomFilter.put(key);
        }
        publishInvalidation(r.invalidationTopic, key);
        if (metrics != null) metrics.recordPut(namespace, entity);
    }

    @Override
    public void evict(String namespace, String entity, String id, String version, Map<String, Object> attrs) {
        final EffectiveRule r = ruleLocator.resolve(namespace, entity);
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        if (r.l2Enabled) {
            if (r.writeStrategy == org.dw.cache.config.CacheWriteProperties.Strategy.BEHIND && writeBehindQueue != null) {
                writeBehindQueue.offer(WriteBehindTask.evict(key));
            } else {
                manager.level2().evict(key);
            }
        }
        manager.level1().evict(key);
        publishInvalidation(r.invalidationTopic, key);
        if (metrics != null) metrics.recordEvict(namespace, entity);
    }

    private Duration addJitter(Duration ttl, double percent) {
        if (ttl == null || ttl.isZero() || ttl.isNegative() || percent <= 0) return ttl;
        double base = ttl.toMillis();
        double jitter = (random.nextDouble() * 2 - 1) * percent;
        long millis = Math.max(1L, Math.round(base * (1 + jitter)));
        return Duration.ofMillis(millis);
    }

    private void publishInvalidation(String topicName, String key) {
        if (redissonClient == null || topicName == null || topicName.isEmpty()) return;
        RTopic topic = redissonClient.getTopic(topicName);
        topic.publish(key);
    }
}

