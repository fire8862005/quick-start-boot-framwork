package org.dw.cache.core.support;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreValue;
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
    public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
        return Optional.empty();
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
