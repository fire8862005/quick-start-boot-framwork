package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.core.CacheFacade;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.spi.CacheKey;
import org.dw.cache.spi.CacheKeyGenerator;

/**
 * 简化版门面实现：仅路由到 L2（Phase 1 先不引入 L1/L2 细节）。
 */
public class DefaultCacheFacade implements CacheFacade {

    private final TwoLevelCacheManager manager;

    private final CacheKeyGenerator keyGenerator;

    public DefaultCacheFacade(TwoLevelCacheManager manager, CacheKeyGenerator keyGenerator) {
        this.manager = manager;
        this.keyGenerator = keyGenerator;
    }

    @Override
    public <T> Optional<T> get(CacheKey cacheKey, Class<T> type) {
        String key = keyGenerator.format(cacheKey);
        return manager.level2().get(key, type);
    }

    @Override
    public <T> void put(CacheKey cacheKey, T value, Duration ttl) {
        String key = keyGenerator.format(cacheKey);
        manager.level2().put(key, value, ttl);
    }

    @Override
    public void evict(CacheKey cacheKey) {
        String key = keyGenerator.format(cacheKey);
        manager.level2().evict(key);
    }
}

