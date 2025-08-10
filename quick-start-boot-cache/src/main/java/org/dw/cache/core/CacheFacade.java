package org.dw.cache.core;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * 门面接口：对外提供 Cache-Aside 基础能力（Phase 1 简化版本）。
 */
public interface CacheFacade {

    <T> Optional<T> get(String namespace, String entity, String id, String version, Map<String, Object> attrs, Class<T> type);

    <T> void put(String namespace, String entity, String id, String version, Map<String, Object> attrs, T value, Duration ttl);

    void evict(String namespace, String entity, String id, String version, Map<String, Object> attrs);
}

