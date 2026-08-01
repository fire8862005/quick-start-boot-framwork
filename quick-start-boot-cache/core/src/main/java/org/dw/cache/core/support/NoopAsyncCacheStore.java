package org.dw.cache.core.support;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.AsyncCacheStore;

/**
 * 异步远程存储空实现。
 */
public final class NoopAsyncCacheStore implements AsyncCacheStore {

    @Override
    public String storeName() {
        return "none-remote";
    }

    @Override
    public CompletionStage<CacheStoreResult> get(String key, CacheValueType<?> type) {
        return CompletableFuture.completedFuture(CacheStoreResult.miss());
    }

    @Override
    public CompletionStage<Void> put(String key, CacheEntry entry, Duration ttl) {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletionStage<Void> evict(String key) {
        return CompletableFuture.completedFuture(null);
    }

}
