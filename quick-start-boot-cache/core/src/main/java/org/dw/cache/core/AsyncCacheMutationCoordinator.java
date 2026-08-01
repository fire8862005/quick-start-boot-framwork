package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.support.NoopAsyncCacheStore;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;

/**
 * 异步缓存变更协调器。
 */
public final class AsyncCacheMutationCoordinator {

    private final CacheStore localStore;

    private final AsyncCacheStore remoteStore;

    private final CacheInvalidationBus invalidationBus;

    private final String instanceId;

    public AsyncCacheMutationCoordinator(CacheStore localStore, AsyncCacheStore remoteStore,
            CacheInvalidationBus invalidationBus, String instanceId) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStore = remoteStore == null ? new NoopAsyncCacheStore() : remoteStore;
        this.invalidationBus = invalidationBus == null ? new NoopCacheInvalidationBus() : invalidationBus;
        this.instanceId = instanceId;
    }

    public CompletionStage<Void> put(CacheKey key, Object value, CachePolicyDefinition policy) {
        if (value == null && !policy.isCacheNullValues()) {
            return evict(key, policy);
        }
        long now = System.currentTimeMillis();
        CacheEntry entry = value == null ? CacheEntry.nullValue(now) : CacheEntry.of(value, now);
        if (!policy.getLogicalExpireAfter().isZero()) {
            entry = entry.withLogicalExpiry(now + policy.getLogicalExpireAfter().toMillis());
        }
        CacheEntry finalEntry = entry;
        Duration ttl = value == null ? policy.getNullValueTimeToLive() : policy.getTimeToLive();
        CompletionStage<Void> remote = policy.isRemoteEnabled() ? remoteStore.put(key.toStorageKey(), entry, ttl)
                : CompletableFuture.completedFuture(null);
        return remote.thenRun(() -> {
            if (policy.isLocalEnabled())
                localStore.put(key.toStorageKey(), finalEntry, ttl);
            publish(key, policy);
        });
    }

    public CompletionStage<Void> evict(CacheKey key, CachePolicyDefinition policy) {
        CompletionStage<Void> remote = policy.isRemoteEnabled() ? remoteStore.evict(key.toStorageKey())
                : CompletableFuture.completedFuture(null);
        return remote.thenRun(() -> {
            if (policy.isLocalEnabled())
                localStore.evict(key.toStorageKey());
            publish(key, policy);
        });
    }

    private void publish(CacheKey key, CachePolicyDefinition policy) {
        if (policy.isInvalidationEnabled() && policy.isRemoteEnabled()) {
            invalidationBus.publish(new CacheInvalidationEvent(instanceId, key.cacheName(), key.toStorageKey()));
        }
    }

}
