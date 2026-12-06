package org.dw.cache.core;

import java.util.Map;

import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.QuickCacheEventPublisher;

/**
 * 统一变更观测与失效广播辅助器。
 * <p>
 * 由同步、异步、响应式三条变更路径共同复用，保证 PUT/EVICT/FAILURE 事件阶段、故障上报与失效广播异常隔离完全一致。
 */
public final class CacheMutationObserver {

    private final SafeCacheObserver observer;

    private final CacheFailureTranslator failureTranslator;

    public CacheMutationObserver(CacheFailureHandler failureHandler, QuickCacheEventPublisher eventPublisher,
            CacheFailureTranslator failureTranslator) {
        this.observer = new SafeCacheObserver(eventPublisher, failureHandler);
        this.failureTranslator = failureTranslator == null ? new CacheFailureTranslator() : failureTranslator;
    }

    public void recordRemotePut(CacheKey cacheKey, String policyName, String storeName) {
        observer.publish(new QuickCacheEvent(QuickCacheEventType.PUT, cacheKey, policyName, storeName,
                CacheEventStages.REMOTE_WRITE, null));
    }

    public void recordLocalPut(CacheKey cacheKey, String policyName, String storeName) {
        observer.publish(new QuickCacheEvent(QuickCacheEventType.PUT, cacheKey, policyName, storeName,
                CacheEventStages.LOCAL_WRITE, null));
    }

    public void recordEvict(CacheKey cacheKey, String policyName) {
        observer.publish(new QuickCacheEvent(QuickCacheEventType.EVICT, cacheKey, policyName, null,
                CacheEventStages.EVICT, null));
    }

    public QuickCacheException recordMutationFailure(QuickCacheOperationType operationType, String stage,
            CacheKey cacheKey, String policyName, RuntimeException runtimeException) {
        QuickCacheException translated = failureTranslator.toBackend(cacheKey, stage, runtimeException);
        observer
            .handleFailure(new CacheFailure(operationType, cacheKey, policyName, stage, translated, false, Map.of()));
        observer
            .publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, policyName, null, stage, translated));
        return translated;
    }

    public void recordInvalidationFailure(QuickCacheOperationType operationType, CacheKey cacheKey, String policyName,
            RuntimeException runtimeException) {
        QuickCacheException translated = failureTranslator.toBackend(cacheKey, CacheEventStages.INVALIDATE,
                runtimeException);
        observer.handleFailure(new CacheFailure(operationType, cacheKey, policyName, CacheEventStages.INVALIDATE,
                translated, true, Map.of()));
        observer.publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, policyName, null,
                CacheEventStages.INVALIDATE, translated));
    }

    public void publishInvalidation(CacheInvalidationBus invalidationBus, String instanceId,
            QuickCacheOperationType operationType, CacheKey cacheKey, String policyName, String storageKey,
            CachePolicyDefinition policy) {
        if (!policy.isInvalidationEnabled() || !policy.isRemoteEnabled()) {
            return;
        }
        try {
            invalidationBus.publish(new CacheInvalidationEvent(instanceId, cacheKey.cacheName(), storageKey));
        }
        catch (RuntimeException runtimeException) {
            // 失效广播是最终一致性通知；广播失败不回滚已成功写入/删除，也不阻断业务返回，仅上报观测故障。
            recordInvalidationFailure(operationType, cacheKey, policyName, runtimeException);
        }
    }

}
