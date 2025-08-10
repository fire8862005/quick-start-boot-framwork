package org.dw.cache.manager.impl;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.core.CacheClient;
import org.dw.cache.manager.TwoLevelCacheManager;

/**
 * Phase 1：先提供一个 Noop 管理器，便于骨架打通构建。
 */
public class NoopTwoLevelCacheManager implements TwoLevelCacheManager {

    private static final CacheClient NOOP = new CacheClient() {
        @Override
        public <T> Optional<T> get(String key, Class<T> type) {
            return Optional.empty();
        }

        @Override
        public <T> void put(String key, T value, Duration ttl) {
            // no-op
        }

        @Override
        public void evict(String key) {
            // no-op
        }
    };

    @Override
    public CacheClient level1() {
        return NOOP;
    }

    @Override
    public CacheClient level2() {
        return NOOP;
    }
}

