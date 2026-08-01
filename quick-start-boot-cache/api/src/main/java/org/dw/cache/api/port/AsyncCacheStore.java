package org.dw.cache.api.port;

import java.time.Duration;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;

/**
 * 异步缓存存储端口。
 */
public interface AsyncCacheStore {

    String storeName();

    CompletionStage<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType);

    CompletionStage<Void> put(String storageKey, CacheEntry entry, Duration ttl);

    CompletionStage<Void> evict(String storageKey);

}
