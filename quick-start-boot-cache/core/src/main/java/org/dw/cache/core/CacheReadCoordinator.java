package org.dw.cache.core;

import java.util.Map;
import java.util.Optional;

import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.support.NoopCacheStore;
import org.springframework.lang.Nullable;

/**
 * 同步缓存读取协调器，只负责分层读取和本地回填。
 */
public class CacheReadCoordinator {

    private final CacheStore localStore;

    private final CacheStore remoteStore;

    private final boolean remoteStoreAvailable;

    private final SafeCacheObserver observer;

    private final CacheFailureTranslator failureTranslator;

    public CacheReadCoordinator(@Nullable CacheStore localStore, @Nullable CacheStore remoteStore,
            CacheFailureHandler failureHandler, QuickCacheEventPublisher eventPublisher,
            CacheFailureTranslator failureTranslator) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStoreAvailable = remoteStore != null && !(remoteStore instanceof NoopCacheStore);
        this.remoteStore = remoteStore == null ? new NoopCacheStore("none-remote") : remoteStore;
        this.observer = new SafeCacheObserver(eventPublisher, failureHandler);
        this.failureTranslator = failureTranslator;
    }

    public <T> ReadResult<T> read(QuickCacheGetRequest<T> request, CachePolicyDefinition policy) {
        long now = System.currentTimeMillis();
        if (policy.isLocalEnabled()) {
            ReadResult<T> local = readFromStore(localStore, request, CacheEventStages.LOCAL_READ, now);
            if (local.hit()) {
                return local;
            }
        }
        if (policy.isRemoteEnabled()) {
            ReadResult<T> remote = readFromStore(remoteStore, request, CacheEventStages.REMOTE_READ, now);
            if (remote.hit()) {
                if (policy.isLocalEnabled() && remote.remainingTtl() != null) {
                    localStore.put(request.cacheKey().toStorageKey(), remote.entry(), remote.remainingTtl());
                    publish(QuickCacheEventType.PUT, request.cacheKey(), request.policyName(), localStore.storeName(),
                            CacheEventStages.LOCAL_BACKFILL, null);
                }
                return remote;
            }
        }
        publish(QuickCacheEventType.MISS, request.cacheKey(), request.policyName(), null, CacheEventStages.READ, null);
        return ReadResult.miss();
    }

    public boolean hasRemoteStore() {
        return remoteStoreAvailable;
    }

    private <T> ReadResult<T> readFromStore(CacheStore store, QuickCacheGetRequest<T> request, String stage, long now) {
        try {
            CacheStoreResult storeResult = store.get(request.cacheKey().toStorageKey(), request.valueType());
            if (!storeResult.hit()) {
                publish(QuickCacheEventType.MISS, request.cacheKey(), request.policyName(), store.storeName(), stage,
                        null);
                return ReadResult.miss();
            }
            CacheEntry entry = storeResult.entry();
            T value = unwrap(entry, request.valueType(), request.cacheKey(), stage);
            publish(QuickCacheEventType.HIT, request.cacheKey(), request.policyName(), store.storeName(), stage, null);
            return ReadResult.hit(value, entry, storeResult.remainingTtl(), entry.isLogicalExpired(now));
        }
        catch (QuickCacheException exception) {
            handleFailure(request.cacheKey(), stage, exception, exception.isRetryable());
            if (!exception.isRetryable()) {
                throw exception;
            }
            return ReadResult.miss();
        }
        catch (RuntimeException exception) {
            QuickCacheException translated = failureTranslator.toBackend(request.cacheKey(), stage, exception);
            handleFailure(request.cacheKey(), stage, translated, true);
            return ReadResult.miss();
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T unwrap(CacheEntry entry, CacheValueType<T> valueType, CacheKey cacheKey, String stage) {
        if (entry.isNullValue() || entry.getValue() == null) {
            return null;
        }
        Object value = entry.getValue();
        if (valueType.rawType() == Object.class || valueType.rawType().isInstance(value)) {
            return (T) value;
        }
        throw failureTranslator.toSerialization(cacheKey, stage, new IllegalStateException(
                "缓存值类型不匹配: expected=" + valueType.type().getTypeName() + ", actual=" + value.getClass().getName()));
    }

    private void handleFailure(CacheKey cacheKey, String stage, QuickCacheException failure, boolean recoverable) {
        observer.handleFailure(new CacheFailure(QuickCacheOperationType.CACHEABLE, cacheKey, null, stage, failure,
                recoverable, Map.of()));
        publish(QuickCacheEventType.FAILURE, cacheKey, null, null, stage, failure);
    }

    private void publish(QuickCacheEventType type, CacheKey key, String policyName, String storeName, String stage,
            Throwable failure) {
        observer.publish(new QuickCacheEvent(type, key, policyName, storeName, stage, failure));
    }

    public record ReadResult<T>(boolean hit, T value, CacheEntry entry, java.time.Duration remainingTtl,
            boolean refreshSuggested) {
        public static <T> ReadResult<T> miss() {
            return new ReadResult<>(false, null, null, null, false);
        }

        public static <T> ReadResult<T> hit(T value, CacheEntry entry, java.time.Duration ttl, boolean refresh) {
            return new ReadResult<>(true, value, entry, ttl, refresh);
        }

        public Optional<T> asOptional() {
            return hit ? Optional.ofNullable(value) : Optional.empty();
        }
    }

}
