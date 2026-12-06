package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.support.NoopAsyncCacheStore;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;
import org.springframework.lang.Nullable;

/**
 * 异步缓存变更协调器。
 */
public final class AsyncCacheMutationCoordinator {

    private final CacheStore localStore;

    private final AsyncCacheStore remoteStore;

    private final CacheInvalidationBus invalidationBus;

    private final boolean remoteStoreAvailable;

    private final boolean invalidationBusAvailable;

    private final CacheMutationObserver mutationObserver;

    private final String instanceId;

    public AsyncCacheMutationCoordinator(@Nullable CacheStore localStore, @Nullable AsyncCacheStore remoteStore,
            @Nullable CacheInvalidationBus invalidationBus, String instanceId) {
        this(localStore, remoteStore, invalidationBus, null, null, null, instanceId);
    }

    public AsyncCacheMutationCoordinator(@Nullable CacheStore localStore, @Nullable AsyncCacheStore remoteStore,
            @Nullable CacheInvalidationBus invalidationBus, @Nullable CacheFailureHandler failureHandler,
            @Nullable QuickCacheEventPublisher eventPublisher, @Nullable CacheFailureTranslator failureTranslator,
            String instanceId) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStoreAvailable = remoteStore != null && !(remoteStore instanceof NoopAsyncCacheStore);
        this.remoteStore = remoteStore == null ? new NoopAsyncCacheStore() : remoteStore;
        this.invalidationBusAvailable = invalidationBus != null
                && !(invalidationBus instanceof NoopCacheInvalidationBus);
        this.invalidationBus = invalidationBus == null ? new NoopCacheInvalidationBus() : invalidationBus;
        this.mutationObserver = new CacheMutationObserver(failureHandler, eventPublisher, failureTranslator);
        this.instanceId = instanceId;
    }

    public boolean hasRemoteStore() {
        return remoteStoreAvailable;
    }

    public boolean hasInvalidationBus() {
        return invalidationBusAvailable;
    }

    public CompletionStage<Void> put(CacheKey key, Object value, CachePolicyDefinition policy) {
        return put(key, policy.getName(), value, policy);
    }

    public CompletionStage<Void> put(CacheKey key, String policyName, Object value, CachePolicyDefinition policy) {
        if (value == null && !policy.isCacheNullValues()) {
            return evict(key, policyName, policy);
        }
        CacheEntry entry = CacheEntryFactory.create(value, policy, System.currentTimeMillis());
        Duration ttl = CacheTtlResolver.resolve(entry, policy);
        String storageKey = key.toStorageKey();
        AtomicBoolean remoteCommitted = new AtomicBoolean(false);
        CompletionStage<Void> remote = policy.isRemoteEnabled() ? CompletableFuture.completedFuture(null)
            .thenCompose(ignored -> remoteStore.put(storageKey, entry, ttl))
            .thenRun(() -> {
                remoteCommitted.set(true);
                mutationObserver.recordRemotePut(key, policyName, remoteStore.storeName());
            }) : CompletableFuture.completedFuture(null);
        CompletionStage<Void> writeStage = remote.thenRun(() -> {
            if (policy.isLocalEnabled()) {
                localStore.put(storageKey, entry, ttl);
                mutationObserver.recordLocalPut(key, policyName, localStore.storeName());
            }
        });
        return writeStage.handle((ignored, failure) -> {
            if (failure != null) {
                RuntimeException translated = handleMutationFailure(QuickCacheOperationType.PUT, CacheEventStages.WRITE,
                        key, policyName, failure);
                if (remoteCommitted.get()) {
                    mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.PUT, key,
                            policyName, storageKey, policy);
                }
                throw translated;
            }
            mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.PUT, key,
                    policyName, storageKey, policy);
            return null;
        });
    }

    public CompletionStage<Void> evict(CacheKey key, CachePolicyDefinition policy) {
        return evict(key, policy.getName(), policy);
    }

    public CompletionStage<Void> evict(CacheKey key, String policyName, CachePolicyDefinition policy) {
        String storageKey = key.toStorageKey();
        AtomicBoolean remoteCommitted = new AtomicBoolean(false);
        CompletionStage<Void> remote = policy.isRemoteEnabled() ? CompletableFuture.completedFuture(null)
            .thenCompose(ignored -> remoteStore.evict(storageKey))
            .thenRun(() -> remoteCommitted.set(true)) : CompletableFuture.completedFuture(null);
        CompletionStage<Void> evictStage = remote.thenRun(() -> {
            if (policy.isLocalEnabled()) {
                localStore.evict(storageKey);
            }
            mutationObserver.recordEvict(key, policyName);
        });
        return evictStage.handle((ignored, failure) -> {
            if (failure != null) {
                RuntimeException translated = handleMutationFailure(QuickCacheOperationType.EVICT,
                        CacheEventStages.EVICT, key, policyName, failure);
                if (remoteCommitted.get()) {
                    mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.EVICT,
                            key, policyName, storageKey, policy);
                }
                throw translated;
            }
            mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.EVICT, key,
                    policyName, storageKey, policy);
            return null;
        });
    }

    private RuntimeException handleMutationFailure(QuickCacheOperationType operationType, String stage, CacheKey key,
            String policyName, Throwable failure) {
        Throwable root = unwrap(failure);
        if (root instanceof Error error) {
            throw error;
        }
        RuntimeException runtimeException = root instanceof RuntimeException re ? re
                : new IllegalStateException("异步缓存变更失败", root);
        return mutationObserver.recordMutationFailure(operationType, stage, key, policyName, runtimeException);
    }

    private Throwable unwrap(Throwable failure) {
        Throwable current = failure;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

}
