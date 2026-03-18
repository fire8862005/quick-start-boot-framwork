package org.dw.cache.core;

import java.time.Duration;
import java.util.Map;

import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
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
 * 统一负责 put / evict 的两层写入、失效广播和失败事件发布，
 * 保证注解链路与编程式网关写路径行为一致。
 */
public class CacheWriteCoordinator {

    private final CacheStore localStore;
    private final CacheStore remoteStore;
    private final CacheInvalidationBus invalidationBus;
    private final CacheFailureHandler failureHandler;
    private final QuickCacheEventPublisher eventPublisher;
    private final CacheFailureTranslator failureTranslator;
    private final String instanceId;

    public CacheWriteCoordinator(@Nullable CacheStore localStore,
                                 @Nullable CacheStore remoteStore,
                                 @Nullable CacheInvalidationBus invalidationBus,
                                 CacheFailureHandler failureHandler,
                                 QuickCacheEventPublisher eventPublisher,
                                 CacheFailureTranslator failureTranslator,
                                 String instanceId) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStore = remoteStore == null ? new NoopCacheStore("none-remote") : remoteStore;
        this.invalidationBus = invalidationBus == null ? new NoopCacheInvalidationBus() : invalidationBus;
        this.failureHandler = failureHandler;
        this.eventPublisher = eventPublisher;
        this.failureTranslator = failureTranslator;
        this.instanceId = instanceId;
    }

    public void put(CacheKey cacheKey, String policyName, Object value, CachePolicyDefinition policy) {
        if (value == null && !policy.isCacheNullValues()) {
            // 对于“不缓存 null”的策略，写入 null 等价于主动删缓存。
            evict(cacheKey, policyName, policy);
            return;
        }
        CacheEntry entry = buildEntry(value, policy);
        String storageKey = cacheKey.toStorageKey();
        try {
            if (policy.isRemoteEnabled()) {
                remoteStore.put(storageKey, entry, resolveRemoteTtl(entry, policy));
                eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.PUT, cacheKey, policyName,
                        remoteStore.storeName(), "remote", null));
            }
            if (policy.isLocalEnabled()) {
                // 本地层写入总是在远程层之后，确保本地尽量看到的是已经成功下沉到远程层的新值。
                localStore.put(storageKey, entry, policy.getTimeToLive());
                eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.PUT, cacheKey, policyName,
                        localStore.storeName(), "local", null));
            }
            if (policy.isInvalidationEnabled() && policy.isRemoteEnabled()) {
                invalidationBus.publish(new CacheInvalidationEvent(instanceId, cacheKey.cacheName(), storageKey));
            }
        } catch (RuntimeException runtimeException) {
            QuickCacheException translated = failureTranslator.toBackend(cacheKey, "write", runtimeException);
            failureHandler.handle(new CacheFailure(QuickCacheOperationType.PUT, cacheKey, policyName,
                    "write", translated, false, Map.of()));
            eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, policyName,
                    null, "write", translated));
            throw translated;
        }
    }

    public void evict(CacheKey cacheKey, String policyName, CachePolicyDefinition policy) {
        String storageKey = cacheKey.toStorageKey();
        try {
            if (policy.isRemoteEnabled()) {
                remoteStore.evict(storageKey);
            }
            if (policy.isLocalEnabled()) {
                localStore.evict(storageKey);
            }
            if (policy.isInvalidationEnabled() && policy.isRemoteEnabled()) {
                invalidationBus.publish(new CacheInvalidationEvent(instanceId, cacheKey.cacheName(), storageKey));
            }
            eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.EVICT, cacheKey, policyName,
                    null, "evict", null));
        } catch (RuntimeException runtimeException) {
            QuickCacheException translated = failureTranslator.toBackend(cacheKey, "evict", runtimeException);
            failureHandler.handle(new CacheFailure(QuickCacheOperationType.EVICT, cacheKey, policyName,
                    "evict", translated, false, Map.of()));
            eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, policyName,
                    null, "evict", translated));
            throw translated;
        }
    }

    private CacheEntry buildEntry(Object value, CachePolicyDefinition policy) {
        CacheEntry baseEntry = value == null ? CacheEntry.nullValue() : CacheEntry.of(value);
        if (policy.getLogicalExpireAfter() == null || policy.getLogicalExpireAfter().isZero()
                || policy.getLogicalExpireAfter().isNegative()) {
            return baseEntry;
        }
        long now = System.currentTimeMillis();
        long cooldownMillis = safeMillis(policy.getRefreshCooldown());
        return baseEntry.withLogicalWindow(now + policy.getLogicalExpireAfter().toMillis(), cooldownMillis, now);
    }

    private Duration resolveRemoteTtl(CacheEntry entry, CachePolicyDefinition policy) {
        if (entry.isNullValue()) {
            return policy.getNullValueTimeToLive();
        }
        return policy.getTimeToLive();
    }

    private long safeMillis(Duration duration) {
        return duration == null ? 0L : Math.max(0L, duration.toMillis());
    }
}
