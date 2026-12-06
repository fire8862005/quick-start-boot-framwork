package org.dw.cache.core;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;
import org.springframework.lang.Nullable;

/**
 * 缓存写入协调器。
 * <p>
 * 统一负责 put / evict 的两层写入、失效广播和失败事件发布， 保证注解链路与编程式网关写路径行为一致。
 */
public class CacheWriteCoordinator {

    private final CacheStore localStore;

    private final CacheStore remoteStore;

    private final CacheInvalidationBus invalidationBus;

    private final boolean remoteStoreAvailable;

    private final boolean invalidationBusAvailable;

    private final CacheMutationObserver mutationObserver;

    private final String instanceId;

    public CacheWriteCoordinator(@Nullable CacheStore localStore, @Nullable CacheStore remoteStore,
            @Nullable CacheInvalidationBus invalidationBus, CacheFailureHandler failureHandler,
            QuickCacheEventPublisher eventPublisher, CacheFailureTranslator failureTranslator, String instanceId) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStoreAvailable = remoteStore != null && !(remoteStore instanceof NoopCacheStore);
        this.remoteStore = remoteStore == null ? new NoopCacheStore("none-remote") : remoteStore;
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

    public void put(CacheKey cacheKey, String policyName, Object value, CachePolicyDefinition policy) {
        if (value == null && !policy.isCacheNullValues()) {
            // 对于“不缓存 null”的策略，写入 null 等价于主动删缓存。
            evict(cacheKey, policyName, policy);
            return;
        }
        CacheEntry entry = CacheEntryFactory.create(value, policy, System.currentTimeMillis());
        Duration ttl = CacheTtlResolver.resolve(entry, policy);
        String storageKey = cacheKey.toStorageKey();
        boolean remoteCommitted = false;
        try {
            if (policy.isRemoteEnabled()) {
                remoteStore.put(storageKey, entry, ttl);
                remoteCommitted = true;
                mutationObserver.recordRemotePut(cacheKey, policyName, remoteStore.storeName());
            }
            if (policy.isLocalEnabled()) {
                // 本地层写入总是在远程层之后，确保本地尽量看到的是已经成功下沉到远程层的新值。
                localStore.put(storageKey, entry, ttl);
                mutationObserver.recordLocalPut(cacheKey, policyName, localStore.storeName());
            }
        }
        catch (RuntimeException runtimeException) {
            RuntimeException translated = mutationObserver.recordMutationFailure(QuickCacheOperationType.PUT,
                    CacheEventStages.WRITE, cacheKey, policyName, runtimeException);
            if (remoteCommitted) {
                mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.PUT, cacheKey,
                        policyName, storageKey, policy);
            }
            throw translated;
        }
        mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.PUT, cacheKey,
                policyName, storageKey, policy);
    }

    public void evict(CacheKey cacheKey, String policyName, CachePolicyDefinition policy) {
        String storageKey = cacheKey.toStorageKey();
        boolean remoteCommitted = false;
        try {
            if (policy.isRemoteEnabled()) {
                remoteStore.evict(storageKey);
                remoteCommitted = true;
            }
            if (policy.isLocalEnabled()) {
                localStore.evict(storageKey);
            }
            mutationObserver.recordEvict(cacheKey, policyName);
        }
        catch (RuntimeException runtimeException) {
            RuntimeException translated = mutationObserver.recordMutationFailure(QuickCacheOperationType.EVICT,
                    CacheEventStages.EVICT, cacheKey, policyName, runtimeException);
            if (remoteCommitted) {
                mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.EVICT,
                        cacheKey, policyName, storageKey, policy);
            }
            throw translated;
        }
        mutationObserver.publishInvalidation(invalidationBus, instanceId, QuickCacheOperationType.EVICT, cacheKey,
                policyName, storageKey, policy);
    }

}
