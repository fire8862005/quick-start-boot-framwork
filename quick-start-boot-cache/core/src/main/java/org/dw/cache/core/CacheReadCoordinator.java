package org.dw.cache.core;

import java.util.Map;
import java.util.Optional;

import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheLockToken;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.support.NoopCacheLockService;
import org.dw.cache.core.support.NoopCacheStore;
import org.springframework.lang.Nullable;

/**
 * 缓存读取协调器。
 * <p>
 * 负责把“先本地、再远程、最后 miss 回源”的读路径协调成统一语义，
 * 同时处理逻辑过期判断、远程回填本地和锁服务接入。
 */
public class CacheReadCoordinator {

    private final CacheStore localStore;
    private final CacheStore remoteStore;
    private final CacheLockService lockService;
    private final CacheFailureHandler failureHandler;
    private final QuickCacheEventPublisher eventPublisher;
    private final CacheFailureTranslator failureTranslator;

    public CacheReadCoordinator(@Nullable CacheStore localStore,
                                @Nullable CacheStore remoteStore,
                                @Nullable CacheLockService lockService,
                                CacheFailureHandler failureHandler,
                                QuickCacheEventPublisher eventPublisher,
                                CacheFailureTranslator failureTranslator) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStore = remoteStore == null ? new NoopCacheStore("none-remote") : remoteStore;
        this.lockService = lockService == null ? new NoopCacheLockService() : lockService;
        this.failureHandler = failureHandler;
        this.eventPublisher = eventPublisher;
        this.failureTranslator = failureTranslator;
    }

    public <T> ReadResult<T> read(QuickCacheGetRequest<T> request, CachePolicyDefinition policy) {
        long now = System.currentTimeMillis();
        String storageKey = request.cacheKey().toStorageKey();
        if (policy.isLocalEnabled()) {
            ReadResult<T> localResult = readFromStore(localStore, request, "local", now);
            if (localResult.hit()) {
                return localResult;
            }
        }
        if (policy.isRemoteEnabled()) {
            ReadResult<T> remoteResult = readFromStore(remoteStore, request, "remote", now);
            if (remoteResult.hit()) {
                if (policy.isLocalEnabled() && remoteResult.remainingTtl() != null) {
                    // 远程命中回填本地时使用“远程剩余 TTL”，避免本地缓存寿命被意外拉长。
                    localStore.put(storageKey, remoteResult.entry(), remoteResult.remainingTtl());
                }
                return remoteResult;
            }
        }
        eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.MISS, request.cacheKey(),
                request.policyName(), null, null, null));
        return ReadResult.miss();
    }

    public Optional<CacheLockToken> tryLock(CacheKey cacheKey, CachePolicyDefinition policy) {
        return tryLock(cacheKey, policy.getLockWaitTime(), policy.getLockLeaseTime());
    }

    Optional<CacheLockToken> tryLock(CacheKey cacheKey, java.time.Duration waitTime, java.time.Duration leaseTime) {
        try {
            return lockService.tryLock(cacheKey.toStorageKey(), waitTime, leaseTime);
        } catch (RuntimeException runtimeException) {
            // 锁服务异常也纳入统一失败链路，而不是让底层客户端异常直接冒出去。
            QuickCacheException translated = failureTranslator.toLock(cacheKey, runtimeException);
            handleFailure(cacheKey, "lock", translated, false);
            throw translated;
        }
    }

    boolean hasRemoteStore() {
        return !(remoteStore instanceof org.dw.cache.core.support.NoopCacheStore);
    }

    boolean hasLockService() {
        return !(lockService instanceof org.dw.cache.core.support.NoopCacheLockService);
    }

    private <T> ReadResult<T> readFromStore(CacheStore store,
                                            QuickCacheGetRequest<T> request,
                                            String stage,
                                            long now) {
        try {
            Optional<CacheStoreValue> optional = store.get(request.cacheKey().toStorageKey(), request.valueType());
            if (optional.isEmpty()) {
                eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.MISS, request.cacheKey(),
                        request.policyName(), store.storeName(), stage, null));
                return ReadResult.miss();
            }
            CacheStoreValue storeValue = optional.get();
            CacheEntry entry = storeValue.entry();
            T value = unwrap(entry, request.valueType(), request.cacheKey(), stage);
            boolean refreshSuggested = entry.isLogicalExpired(now) && entry.canRefresh(now);
            eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.HIT, request.cacheKey(),
                    request.policyName(), store.storeName(), stage, null));
            return ReadResult.hit(value, entry, storeValue.remainingTtl(), refreshSuggested);
        } catch (QuickCacheException quickCacheException) {
            handleFailure(request.cacheKey(), stage, quickCacheException, quickCacheException.isRetryable());
            if (!quickCacheException.isRetryable()) {
                throw quickCacheException;
            }
            return ReadResult.miss();
        } catch (RuntimeException runtimeException) {
            QuickCacheException translated = failureTranslator.toBackend(request.cacheKey(), stage, runtimeException);
            handleFailure(request.cacheKey(), stage, translated, true);
            return ReadResult.miss();
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T unwrap(CacheEntry entry, Class<T> valueType, CacheKey cacheKey, String stage) {
        if (entry.isNullValue()) {
            return null;
        }
        Object value = entry.getValue();
        if (value == null) {
            return null;
        }
        if (valueType == Object.class || valueType.isInstance(value)) {
            return (T) value;
        }
        // 一旦缓存里出现和目标类型不匹配的值，不按 miss 处理，直接抛序列化异常帮助定位污染来源。
        throw failureTranslator.toSerialization(cacheKey, stage,
                new IllegalStateException("缓存值类型不匹配: expected=" + valueType.getName() + ", actual=" + value.getClass().getName()));
    }

    private void handleFailure(CacheKey cacheKey, String stage, QuickCacheException failure, boolean recoverable) {
        failureHandler.handle(new CacheFailure(QuickCacheOperationType.CACHEABLE, cacheKey, null, stage,
                failure, recoverable, Map.of()));
        eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, null, null, stage, failure));
    }

    public record ReadResult<T>(boolean hit, T value, CacheEntry entry, java.time.Duration remainingTtl, boolean refreshSuggested) {

        public static <T> ReadResult<T> miss() {
            return new ReadResult<>(false, null, null, null, false);
        }

        public static <T> ReadResult<T> hit(T value, CacheEntry entry, java.time.Duration remainingTtl, boolean refreshSuggested) {
            return new ReadResult<>(true, value, entry, remainingTtl, refreshSuggested);
        }

        public Optional<T> asOptional() {
            return hit ? Optional.ofNullable(value) : Optional.empty();
        }
    }
}
