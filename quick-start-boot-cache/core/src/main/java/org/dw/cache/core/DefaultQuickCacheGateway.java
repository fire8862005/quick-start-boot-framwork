package org.dw.cache.core;

import java.util.Optional;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheLockToken;
import org.dw.cache.api.port.CacheValueLoader;
import org.dw.cache.api.port.CacheVersionService;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.support.NoopCacheVersionService;

/**
 * 默认编程式缓存出口实现。
 * <p>
 * 与注解链路相比，这里直接面向业务代码暴露统一缓存能力；
 * 无论业务是否走 AOP，最终的读写协调语义都应保持一致。
 */
public class DefaultQuickCacheGateway implements QuickCacheGateway {

    private final CachePolicyResolver policyResolver;
    private final CacheReadCoordinator readCoordinator;
    private final CacheWriteCoordinator writeCoordinator;
    private final CacheRefreshCoordinator refreshCoordinator;
    private final SingleFlightService singleFlightService;
    private final CacheVersionService cacheVersionService;

    public DefaultQuickCacheGateway(CachePolicyResolver policyResolver,
                                    CacheReadCoordinator readCoordinator,
                                    CacheWriteCoordinator writeCoordinator,
                                    CacheRefreshCoordinator refreshCoordinator,
                                    SingleFlightService singleFlightService,
                                    CacheVersionService cacheVersionService) {
        this.policyResolver = policyResolver;
        this.readCoordinator = readCoordinator;
        this.writeCoordinator = writeCoordinator;
        this.refreshCoordinator = refreshCoordinator;
        this.singleFlightService = singleFlightService;
        this.cacheVersionService = cacheVersionService == null ? new NoopCacheVersionService() : cacheVersionService;
    }

    @Override
    public <T> Optional<T> get(QuickCacheGetRequest<T> request) {
        CachePolicyDefinition policy = resolvePolicy(request.policyName());
        CacheKey resolvedKey = resolveReadKey(request.cacheKey(), policy);
        return readCoordinator.read(new QuickCacheGetRequest<>(resolvedKey, request.policyName(), request.valueType()), policy).asOptional();
    }

    @Override
    public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader) {
        return getOrLoad(request, loader, value -> true);
    }

    <T> T getOrLoad(QuickCacheLoadRequest<T> request,
                    CacheValueLoader<T> loader,
                    java.util.function.Predicate<T> cacheDecision) {
        CachePolicyDefinition policy = resolvePolicy(request.policyName());
        CacheKey readKey = resolveReadKey(request.cacheKey(), policy);
        CacheReadCoordinator.ReadResult<T> result = readCoordinator.read(
                new QuickCacheGetRequest<>(readKey, request.policyName(), request.valueType()),
                policy);
        if (result.hit()) {
            if (result.refreshSuggested()) {
                refreshCoordinator.scheduleRefresh(request.cacheKey(), request.policyName(), request.valueType(),
                        policy, loader::load, CacheOperationDescriptor.ReturnStyle.SYNC,
                        value -> put(new QuickCachePutRequest<>(request.cacheKey(), request.policyName(), castValue(value))));
            }
            return result.value();
        }
        String storageKey = readKey.toStorageKey();
        return singleFlightService.executeSync(storageKey, () -> loadWithOptionalLock(request, readKey, policy, loader, cacheDecision));
    }

    @Override
    public <T> void put(QuickCachePutRequest<T> request) {
        CachePolicyDefinition policy = resolvePolicy(request.policyName());
        CacheKey writeKey = resolveWriteKey(request.cacheKey(), policy);
        writeCoordinator.put(writeKey, request.policyName(), request.value(), policy);
    }

    @Override
    public void evict(QuickCacheEvictRequest request) {
        CachePolicyDefinition policy = resolvePolicy(request.policyName());
        CacheKey evictKey = resolveEvictKey(request.cacheKey(), policy);
        writeCoordinator.evict(evictKey, request.policyName(), policy);
    }

    private <T> T loadWithOptionalLock(QuickCacheLoadRequest<T> request,
                                       CacheKey readKey,
                                       CachePolicyDefinition policy,
                                       CacheValueLoader<T> loader,
                                       java.util.function.Predicate<T> cacheDecision) {
        if (!policy.isDistributedLockEnabled() || !policy.isRemoteEnabled()
                || !readCoordinator.hasRemoteStore() || !readCoordinator.hasLockService()) {
            return loadAndStore(request.cacheKey(), request.policyName(), loader, policy, cacheDecision);
        }
        // 这一层是编程式入口的热点保护实现，和注解链路里的规则保持完全一致。
        Optional<CacheLockToken> lockToken = readCoordinator.tryLock(request.cacheKey(), policy);
        if (lockToken.isEmpty()) {
            return waitForCachePopulation(request.cacheKey(), request.policyName(), request.valueType(), policy, loader, cacheDecision);
        }
        try (CacheLockToken ignored = lockToken.get()) {
            Optional<T> retry = get(new QuickCacheGetRequest<>(request.cacheKey(), request.policyName(), request.valueType()));
            return retry.orElseGet(() -> loadAndStore(request.cacheKey(), request.policyName(), loader, policy, cacheDecision));
        }
    }

    private <T> T loadAndStore(CacheKey cacheKey,
                               String policyName,
                               CacheValueLoader<T> loader,
                               CachePolicyDefinition policy,
                               java.util.function.Predicate<T> cacheDecision) {
        try {
            T value = loader.load();
            if (cacheDecision.test(value)) {
                put(new QuickCachePutRequest<>(cacheKey, policyName, value));
            }
            return value;
        } catch (RuntimeException runtimeException) {
            throw runtimeException;
        } catch (Exception exception) {
            throw new CacheConfigurationException("执行缓存加载器失败", exception,
                    java.util.Map.of("cacheName", cacheKey.cacheName(), "entryKey", cacheKey.entryKey()));
        }
    }

    private CachePolicyDefinition resolvePolicy(String policyName) {
        return policyResolver.resolve(policyName);
    }

    CacheKey resolveReadKey(CacheKey cacheKey, String policyName) {
        return resolveReadKey(cacheKey, resolvePolicy(policyName));
    }

    CacheKey resolveWriteKey(CacheKey cacheKey, String policyName) {
        return resolveWriteKey(cacheKey, resolvePolicy(policyName));
    }

    CacheKey resolveEvictKey(CacheKey cacheKey, String policyName) {
        return resolveEvictKey(cacheKey, resolvePolicy(policyName));
    }

    private CacheKey resolveReadKey(CacheKey cacheKey, CachePolicyDefinition policy) {
        if (!policy.isVersioningEnabled()) {
            return cacheKey;
        }
        // 读取始终基于当前版本号解析最终存储键。
        String version = cacheVersionService.currentVersion(cacheKey.cacheName(), cacheKey.entryKey());
        return version == null || version.isBlank()
                ? cacheKey
                : new CacheKey(cacheKey.cacheName(), cacheKey.entryKey(), version);
    }

    private CacheKey resolveWriteKey(CacheKey cacheKey, CachePolicyDefinition policy) {
        if (!policy.isVersioningEnabled()) {
            return cacheKey;
        }
        // 写入时推进新版本，避免旧值覆盖新值。
        String version = cacheVersionService.nextVersion(cacheKey.cacheName(), cacheKey.entryKey());
        return new CacheKey(cacheKey.cacheName(), cacheKey.entryKey(), version);
    }

    private CacheKey resolveEvictKey(CacheKey cacheKey, CachePolicyDefinition policy) {
        if (!policy.isVersioningEnabled()) {
            return cacheKey;
        }
        String version = cacheVersionService.currentVersion(cacheKey.cacheName(), cacheKey.entryKey());
        return version == null || version.isBlank()
                ? cacheKey
                : new CacheKey(cacheKey.cacheName(), cacheKey.entryKey(), version);
    }

    <T> T waitForCachePopulation(CacheKey logicalKey,
                                 String policyName,
                                 Class<T> valueType,
                                 CachePolicyDefinition policy,
                                 CacheValueLoader<T> loader,
                                 java.util.function.Predicate<T> cacheDecision) {
        long deadline = System.currentTimeMillis() + Math.max(50L, policy.getLockLeaseTime().toMillis());
        while (System.currentTimeMillis() < deadline) {
            CacheKey latestReadKey = resolveReadKey(logicalKey, policy);
            CacheReadCoordinator.ReadResult<T> retry = readCoordinator.read(
                    new QuickCacheGetRequest<>(latestReadKey, policyName, valueType),
                    policy);
            if (retry.hit()) {
                return retry.value();
            }
            Optional<CacheLockToken> retryLock = readCoordinator.tryLock(logicalKey, java.time.Duration.ZERO, policy.getLockLeaseTime());
            if (retryLock.isPresent()) {
                try (CacheLockToken ignored = retryLock.get()) {
                    CacheKey lockedReadKey = resolveReadKey(logicalKey, policy);
                    CacheReadCoordinator.ReadResult<T> lockedRetry = readCoordinator.read(
                            new QuickCacheGetRequest<>(lockedReadKey, policyName, valueType),
                            policy);
                    if (lockedRetry.hit()) {
                        return lockedRetry.value();
                    }
                    return loadAndStore(logicalKey, policyName, loader, policy, cacheDecision);
                }
            }
            try {
                Thread.sleep(50L);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                throw new CacheLockException("等待热点键缓存填充被中断", interruptedException,
                        java.util.Map.of("cacheName", logicalKey.cacheName(), "entryKey", logicalKey.entryKey(), "policyName", policyName));
            }
        }
        throw new CacheLockException("等待热点键缓存填充超时", null,
                java.util.Map.of("cacheName", logicalKey.cacheName(), "entryKey", logicalKey.entryKey(), "policyName", policyName));
    }

    @SuppressWarnings("unchecked")
    private <T> T castValue(Object value) {
        return (T) value;
    }
}
