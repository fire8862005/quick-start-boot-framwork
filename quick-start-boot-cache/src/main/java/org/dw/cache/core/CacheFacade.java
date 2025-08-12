package org.dw.cache.core;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.spi.CacheKey;

/**
 * 门面接口：对外提供 Cache-Aside 基础能力（Phase 1 简化版本）。
 */
public interface CacheFacade {

    <T> Optional<T> get(CacheKey cacheKey, Class<T> type);

    <T> void put(CacheKey  cacheKey, T value, Duration ttl);

    void evict(CacheKey  cacheKey);
}

