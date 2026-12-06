package org.dw.cache.core;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.support.NoopAsyncCacheStore;
import org.dw.cache.core.support.NoopCacheStore;

/**
 * 异步缓存读取协调器。
 */
public final class AsyncCacheReadCoordinator {

    private final CacheStore localStore;

    private final AsyncCacheStore remoteStore;

    private final boolean remoteStoreAvailable;

    public AsyncCacheReadCoordinator(CacheStore localStore, AsyncCacheStore remoteStore) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStoreAvailable = remoteStore != null && !(remoteStore instanceof NoopAsyncCacheStore);
        this.remoteStore = remoteStore == null ? new NoopAsyncCacheStore() : remoteStore;
    }

    public boolean hasRemoteStore() {
        return remoteStoreAvailable;
    }

    public <T> CompletionStage<ReadResult<T>> read(QuickCacheGetRequest<T> request, CachePolicyDefinition policy) {
        if (policy.isLocalEnabled()) {
            CacheStoreResult local = localStore.get(request.cacheKey().toStorageKey(), request.valueType());
            if (local.hit()) {
                return CompletableFuture.completedFuture(unwrap(local));
            }
        }
        if (!policy.isRemoteEnabled()) {
            return CompletableFuture.completedFuture(ReadResult.miss());
        }
        return remoteStore.get(request.cacheKey().toStorageKey(), request.valueType()).thenApply(remote -> {
            if (!remote.hit()) {
                return ReadResult.miss();
            }
            if (policy.isLocalEnabled() && remote.remainingTtl() != null) {
                localStore.put(request.cacheKey().toStorageKey(), remote.entry(), remote.remainingTtl());
            }
            return unwrap(remote);
        });
    }

    @SuppressWarnings("unchecked")
    private <T> ReadResult<T> unwrap(CacheStoreResult result) {
        CacheEntry entry = result.entry();
        T value = entry.isNullValue() ? null : (T) entry.getValue();
        return new ReadResult<>(true, value, entry, result.remainingTtl(),
                entry.isLogicalExpired(System.currentTimeMillis()));
    }

    public record ReadResult<T>(boolean hit, T value, CacheEntry entry, java.time.Duration remainingTtl,
            boolean refreshSuggested) {
        public static <T> ReadResult<T> miss() {
            return new ReadResult<>(false, null, null, null, false);
        }
    }

}
