package org.dw.cache.api.port;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;

/**
 * 同步缓存存储端口。
 */
public interface CacheStore {

    String storeName();

    CacheStoreResult get(String storageKey, CacheValueType<?> valueType);

    void put(String storageKey, CacheEntry entry, Duration ttl);

    void evict(String storageKey);

}
