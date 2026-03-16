package org.dw.cache.api.port;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreValue;

/**
 * 缓存存储端口。
 */
public interface CacheStore {

    String storeName();

    Optional<CacheStoreValue> get(String storageKey, Class<?> valueType);

    void put(String storageKey, CacheEntry entry, Duration ttl);

    void evict(String storageKey);
}
