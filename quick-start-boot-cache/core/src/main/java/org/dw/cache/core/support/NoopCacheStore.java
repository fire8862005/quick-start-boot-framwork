package org.dw.cache.core.support;

import java.time.Duration;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheStore;

/**
 * 空实现缓存存储。
 */
public class NoopCacheStore implements CacheStore {

    private final String storeName;

    public NoopCacheStore(String storeName) {
        this.storeName = storeName;
    }

    @Override
    public String storeName() {
        return storeName;
    }

    @Override
    public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
        return CacheStoreResult.miss();
    }

    @Override
    public void put(String storageKey, CacheEntry entry, Duration ttl) {
        // no-op
    }

    @Override
    public void evict(String storageKey) {
        // no-op
    }

}
