package org.dw.cache.core;

import java.time.Duration;
import java.util.Optional;

/**
 * 简化的缓存客户端接口，后续将分 L1/L2 提供不同实现。
 */
public interface CacheClient {

    <T> Optional<T> get(String key, Class<T> type);

    <T> void put(String key, T value, Duration ttl);

    void evict(String key);
}

