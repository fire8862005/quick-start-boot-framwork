package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.dw.cache.core.CacheFacade;
import org.dw.cache.manager.TwoLevelCacheManager;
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
    public <T> Optional<T> get(String namespace, String entity, String id, String version, Map<String, Object> attrs, Class<T> type) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        return manager.level2().get(key, type);
    }

    @Override
    public <T> void put(String namespace, String entity, String id, String version, Map<String, Object> attrs, T value, Duration ttl) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        manager.level2().put(key, value, ttl);
    }

    @Override
    public void evict(String namespace, String entity, String id, String version, Map<String, Object> attrs) {
        String key = keyGenerator.generate(namespace, entity, id, version, attrs);
        manager.level2().evict(key);
    }
}

