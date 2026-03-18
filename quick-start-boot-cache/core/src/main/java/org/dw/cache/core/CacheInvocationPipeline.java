package org.dw.cache.core;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;

import reactor.core.publisher.Mono;

/**
 * 统一缓存调用主链。
 * <p>
 * 所有注解操作最终都会在这里收敛成统一流程：
 * - 解析注解元数据和 SpEL
 * - 判定返回风格（同步 / CompletionStage / Mono）
 * - 先读缓存，再决定是否 single-flight 回源
 * - 按策略回填缓存、触发后台刷新或执行失效
 */
public class CacheInvocationPipeline {

    private final DefaultQuickCacheGateway cacheGateway;
    private final CacheReadCoordinator readCoordinator;
    private final CachePolicyResolver policyResolver;
    private final CacheRefreshCoordinator refreshCoordinator;
    private final SingleFlightService singleFlightService;
    private final CacheMetadataResolver metadataResolver;
    private final SpelValueEvaluator spelValueEvaluator;
    private final CacheGuard cacheGuard;

    public CacheInvocationPipeline(DefaultQuickCacheGateway cacheGateway,
                                   CacheReadCoordinator readCoordinator,
                                   CachePolicyResolver policyResolver,
                                   CacheRefreshCoordinator refreshCoordinator,
                                   SingleFlightService singleFlightService,
                                   CacheMetadataResolver metadataResolver,
                                   SpelValueEvaluator spelValueEvaluator,
                                   CacheGuard cacheGuard) {
        this.cacheGateway = cacheGateway;
        this.readCoordinator = readCoordinator;
        this.policyResolver = policyResolver;
        this.refreshCoordinator = refreshCoordinator;
        this.singleFlightService = singleFlightService;
        this.metadataResolver = metadataResolver;
        this.spelValueEvaluator = spelValueEvaluator;
        this.cacheGuard = cacheGuard;
    }

    public Object executeCacheable(Method method,
                                   Object[] args,
                                   CacheOperationExecutor.InvocationCallback callback,
                                   CacheOperationExecutor.InvocationCallback refreshCallback) throws Throwable {
        CacheOperationDescriptor descriptor = metadataResolver.resolveCacheable(method);
        ResolvedCacheOperation resolved = spelValueEvaluator.resolve(descriptor, method, args, null);
        if (!resolved.conditionMatched()) {
            return callback.proceed();
        }
        return switch (resolved.returnStyle()) {
            case SYNC -> executeCacheableSync(method, args, resolved, callback);
            case COMPLETION_STAGE -> executeCacheableStage(method, args, resolved, callback, refreshCallback);
            case MONO -> executeCacheableMono(method, args, resolved, callback, refreshCallback);
            case FLUX -> throw unsupportedReturnType(method);
        };
    }

    public Object executePut(Method method,
                             Object[] args,
                             CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        CacheOperationDescriptor descriptor = metadataResolver.resolvePut(method);
        ResolvedCacheOperation resolved = spelValueEvaluator.resolve(descriptor, method, args, null);
        if (!resolved.conditionMatched() || !cacheGuard.allow(resolved.resourceName())) {
            return callback.proceed();
        }
        return switch (resolved.returnStyle()) {
            case SYNC -> executePutSync(resolved, callback);
            case COMPLETION_STAGE -> executePutStage(resolved, callback);
            case MONO -> executePutMono(resolved, callback);
            case FLUX -> throw unsupportedReturnType(method);
        };
    }

    public Object executeEvict(Method method,
                               Object[] args,
                               CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        CacheOperationDescriptor descriptor = metadataResolver.resolveEvict(method);
        ResolvedCacheOperation resolved = spelValueEvaluator.resolve(descriptor, method, args, null);
        if (!resolved.conditionMatched() || !cacheGuard.allow(resolved.resourceName())) {
            return callback.proceed();
        }
        return switch (resolved.returnStyle()) {
            case SYNC -> executeEvictSync(resolved, callback);
            case COMPLETION_STAGE -> executeEvictStage(resolved, callback);
            case MONO -> executeEvictMono(resolved, callback);
            case FLUX -> throw unsupportedReturnType(method);
        };
    }

    private Object executeCacheableSync(Method method,
                                        Object[] args,
                                        ResolvedCacheOperation resolved,
                                        CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        CachePolicyDefinition policy = policyResolver.resolve(resolved.policyName());
        CacheKey logicalKey = resolved.cacheKey();
        CacheKey readKey = cacheGateway.resolveReadKey(logicalKey, resolved.policyName());
        @SuppressWarnings("unchecked")
        Class<Object> valueType = (Class<Object>) resolved.valueType();
        CacheReadCoordinator.ReadResult<Object> cached = readCoordinator.read(
                new QuickCacheGetRequest<>(readKey, resolved.policyName(), valueType),
                policy);
        if (cached.hit()) {
            // 命中后如果只是逻辑过期，则先返回旧值，同时异步安排刷新。
            if (cached.refreshSuggested()) {
                scheduleRefresh(logicalKey, resolved, policy, callback);
            }
            return cached.value();
        }
        // 物理 miss 场景先做单机 single-flight，避免同 JVM 下重复回源。
        return singleFlightService.executeSync(readKey.toStorageKey(), () -> {
            try {
                return startSyncLoad(method, args, resolved, callback, policy);
            } catch (Throwable throwable) {
                if (throwable instanceof Exception exception) {
                    throw exception;
                }
                throw new RuntimeException(throwable);
            }
        });
    }

    private Object executeCacheableStage(Method method,
                                         Object[] args,
                                         ResolvedCacheOperation resolved,
                                         CacheOperationExecutor.InvocationCallback callback,
                                         CacheOperationExecutor.InvocationCallback refreshCallback) {
        CachePolicyDefinition policy = policyResolver.resolve(resolved.policyName());
        CacheKey logicalKey = resolved.cacheKey();
        CacheKey readKey = cacheGateway.resolveReadKey(logicalKey, resolved.policyName());
        @SuppressWarnings("unchecked")
        Class<Object> valueType = (Class<Object>) resolved.valueType();
        CacheReadCoordinator.ReadResult<Object> cached = readCoordinator.read(
                new QuickCacheGetRequest<>(readKey, resolved.policyName(), valueType),
                policy);
        if (cached.hit()) {
            if (cached.refreshSuggested()) {
                scheduleRefresh(logicalKey, resolved, policy, refreshCallback);
            }
            return CompletableFuture.completedFuture(cached.value());
        }

        CompletionStage<Object> stage = singleFlightService.executeStage(
                readKey.toStorageKey(),
                () -> startStageLoad(method, args, resolved, callback, policy));
        return stage.whenComplete((value, failure) -> applyGuard(resolved.resourceName(), failure));
    }

    private Object executeCacheableMono(Method method,
                                        Object[] args,
                                        ResolvedCacheOperation resolved,
                                        CacheOperationExecutor.InvocationCallback callback,
                                        CacheOperationExecutor.InvocationCallback refreshCallback) {
        CachePolicyDefinition policy = policyResolver.resolve(resolved.policyName());
        CacheKey logicalKey = resolved.cacheKey();
        CacheKey readKey = cacheGateway.resolveReadKey(logicalKey, resolved.policyName());
        @SuppressWarnings("unchecked")
        Class<Object> valueType = (Class<Object>) resolved.valueType();
        CacheReadCoordinator.ReadResult<Object> cached = readCoordinator.read(
                new QuickCacheGetRequest<>(readKey, resolved.policyName(), valueType),
                policy);
        if (cached.hit()) {
            if (cached.refreshSuggested()) {
                scheduleRefresh(logicalKey, resolved, policy, refreshCallback);
            }
            return Mono.justOrEmpty(cached.value());
        }

        CompletionStage<Object> stage = singleFlightService.executeStage(
                readKey.toStorageKey(),
                () -> startMonoLoad(method, args, resolved, callback, policy));
        return Mono.fromFuture(stage.toCompletableFuture())
                .doOnSuccess(value -> cacheGuard.onSuccess(resolved.resourceName()))
                .doOnError(error -> cacheGuard.onFailure(resolved.resourceName(), error));
    }

    private CompletionStage<Object> startStageLoad(Method method,
                                                   Object[] args,
                                                   ResolvedCacheOperation resolved,
                                                   CacheOperationExecutor.InvocationCallback callback,
                                                   CachePolicyDefinition policy) {
        LoadPermit<Object> permit = awaitLoadPermit(resolved, policy);
        if (permit.cachedHit()) {
            return CompletableFuture.completedFuture(permit.cachedValue());
        }
        if (!cacheGuard.allow(resolved.resourceName())) {
            closeQuietly(permit.lockToken());
            return CompletableFuture.failedStage(new CacheConfigurationException("缓存调用被 guard 拒绝",
                    null, java.util.Map.of("resourceName", resolved.resourceName())));
        }
        try {
            CompletionStage<Object> stage = invokeStage(callback);
            return stage.thenApply(value -> {
                if (spelValueEvaluator.shouldWriteToCache(resolved, method, args, value)) {
                    cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
                }
                return value;
            }).whenComplete((value, failure) -> closeQuietly(permit.lockToken()));
        } catch (Throwable throwable) {
            closeQuietly(permit.lockToken());
            return CompletableFuture.failedStage(throwable);
        }
    }

    private Object startSyncLoad(Method method,
                                 Object[] args,
                                 ResolvedCacheOperation resolved,
                                 CacheOperationExecutor.InvocationCallback callback,
                                 CachePolicyDefinition policy) throws Throwable {
        LoadPermit<Object> permit = awaitLoadPermit(resolved, policy);
        if (permit.cachedHit()) {
            return permit.cachedValue();
        }
        if (!cacheGuard.allow(resolved.resourceName())) {
            closeQuietly(permit.lockToken());
            throw new CacheConfigurationException("缓存调用被 guard 拒绝",
                    null, java.util.Map.of("resourceName", resolved.resourceName()));
        }
        try {
            Object value = invokeSync(callback);
            if (spelValueEvaluator.shouldWriteToCache(resolved, method, args, value)) {
                cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
            }
            cacheGuard.onSuccess(resolved.resourceName());
            return value;
        } catch (Throwable throwable) {
            cacheGuard.onFailure(resolved.resourceName(), throwable);
            throw throwable;
        } finally {
            closeQuietly(permit.lockToken());
        }
    }

    private CompletionStage<Object> startMonoLoad(Method method,
                                                  Object[] args,
                                                  ResolvedCacheOperation resolved,
                                                  CacheOperationExecutor.InvocationCallback callback,
                                                  CachePolicyDefinition policy) {
        LoadPermit<Object> permit = awaitLoadPermit(resolved, policy);
        if (permit.cachedHit()) {
            return CompletableFuture.completedFuture(permit.cachedValue());
        }
        if (!cacheGuard.allow(resolved.resourceName())) {
            closeQuietly(permit.lockToken());
            return CompletableFuture.failedStage(new CacheConfigurationException("缓存调用被 guard 拒绝",
                    null, java.util.Map.of("resourceName", resolved.resourceName())));
        }
        try {
            Mono<Object> mono = invokeMono(callback)
                    .doOnSuccess(value -> {
                        if (spelValueEvaluator.shouldWriteToCache(resolved, method, args, value)) {
                            cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
                        }
                    })
                    .doFinally(signalType -> closeQuietly(permit.lockToken()));
            return mono.toFuture();
        } catch (Throwable throwable) {
            closeQuietly(permit.lockToken());
            return CompletableFuture.failedStage(throwable);
        }
    }

    private LoadPermit<Object> awaitLoadPermit(ResolvedCacheOperation resolved, CachePolicyDefinition policy) {
        CacheKey logicalKey = resolved.cacheKey();
        if (!policy.isDistributedLockEnabled() || !policy.isRemoteEnabled()
                || !readCoordinator.hasRemoteStore() || !readCoordinator.hasLockService()) {
            return LoadPermit.locked(null);
        }
        // 只有远程层和锁服务都启用时，才进入“leader 抢锁 / follower 等待”这条热点保护路径。
        Optional<org.dw.cache.api.port.CacheLockToken> token = readCoordinator.tryLock(logicalKey, policy);
        if (token.isPresent()) {
            return LoadPermit.locked(token.orElse(null));
        }
        long deadline = System.currentTimeMillis() + Math.max(50L, policy.getLockLeaseTime().toMillis());
        while (System.currentTimeMillis() < deadline) {
            CacheKey latestReadKey = cacheGateway.resolveReadKey(logicalKey, resolved.policyName());
            @SuppressWarnings("unchecked")
            Class<Object> valueType = (Class<Object>) resolved.valueType();
            CacheReadCoordinator.ReadResult<Object> retry = readCoordinator.read(
                    new QuickCacheGetRequest<>(latestReadKey, resolved.policyName(), valueType),
                    policy);
            if (retry.hit()) {
                return LoadPermit.cached(retry.value());
            }
            Optional<org.dw.cache.api.port.CacheLockToken> retryLock = readCoordinator.tryLock(
                    logicalKey, Duration.ZERO, policy.getLockLeaseTime());
            if (retryLock.isPresent()) {
                return LoadPermit.locked(retryLock.get());
            }
            try {
                Thread.sleep(50L);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                throw new CacheLockException("等待热点键缓存填充被中断", interruptedException,
                        java.util.Map.of("cacheName", logicalKey.cacheName(),
                                "entryKey", logicalKey.entryKey(),
                                "policyName", resolved.policyName()));
            }
        }
        throw new CacheLockException("等待热点键缓存填充超时", null,
                java.util.Map.of("cacheName", logicalKey.cacheName(),
                        "entryKey", logicalKey.entryKey(),
                        "policyName", resolved.policyName()));
    }

    private Object executePutSync(ResolvedCacheOperation resolved,
                                  CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        try {
            Object result = invokeSync(callback);
            cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), result));
            cacheGuard.onSuccess(resolved.resourceName());
            return result;
        } catch (Throwable throwable) {
            cacheGuard.onFailure(resolved.resourceName(), throwable);
            throw throwable;
        }
    }

    private Object executePutStage(ResolvedCacheOperation resolved,
                                   CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        CompletionStage<Object> stage = invokeStage(callback).thenApply(value -> {
            cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
            return value;
        });
        return stage.whenComplete((value, failure) -> applyGuard(resolved.resourceName(), failure));
    }

    private Object executePutMono(ResolvedCacheOperation resolved,
                                  CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        return invokeMono(callback)
                .doOnSuccess(value -> {
                    cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
                    cacheGuard.onSuccess(resolved.resourceName());
                })
                .doOnError(error -> cacheGuard.onFailure(resolved.resourceName(), error));
    }

    private Object executeEvictSync(ResolvedCacheOperation resolved,
                                    CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        try {
            Object result = invokeSync(callback);
            cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()));
            cacheGuard.onSuccess(resolved.resourceName());
            return result;
        } catch (Throwable throwable) {
            cacheGuard.onFailure(resolved.resourceName(), throwable);
            throw throwable;
        }
    }

    private Object executeEvictStage(ResolvedCacheOperation resolved,
                                     CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        CompletionStage<Object> stage = invokeStage(callback).thenApply(value -> {
            cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()));
            return value;
        });
        return stage.whenComplete((value, failure) -> applyGuard(resolved.resourceName(), failure));
    }

    private Object executeEvictMono(ResolvedCacheOperation resolved,
                                    CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        return invokeMono(callback)
                .doOnSuccess(value -> {
                    cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()));
                    cacheGuard.onSuccess(resolved.resourceName());
                })
                .doOnError(error -> cacheGuard.onFailure(resolved.resourceName(), error));
    }

    private void scheduleRefresh(CacheKey logicalKey,
                                 ResolvedCacheOperation resolved,
                                 CachePolicyDefinition policy,
                                 CacheOperationExecutor.InvocationCallback refreshCallback) {
        // 刷新始终以“逻辑键”作为写回目标，避免版本化键和 refresh 逻辑相互打架。
        refreshCoordinator.scheduleRefresh(logicalKey, resolved.policyName(), resolved.valueType(),
                policy, () -> {
                    try {
                        return refreshCallback.proceed();
                    } catch (Throwable throwable) {
                        throw new CacheConfigurationException("执行后台刷新回源失败", throwable,
                                java.util.Map.of("cacheName", logicalKey.cacheName(), "entryKey", logicalKey.entryKey()));
                    }
                }, resolved.returnStyle(),
                value -> cacheGateway.put(new QuickCachePutRequest<>(logicalKey, resolved.policyName(), value)));
    }

    private Object invokeSync(CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        return callback.proceed();
    }

    @SuppressWarnings("unchecked")
    private CompletionStage<Object> invokeStage(CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        return (CompletionStage<Object>) callback.proceed();
    }

    @SuppressWarnings("unchecked")
    private Mono<Object> invokeMono(CacheOperationExecutor.InvocationCallback callback) throws Throwable {
        return (Mono<Object>) callback.proceed();
    }

    private void applyGuard(String resourceName, Throwable failure) {
        if (failure == null) {
            cacheGuard.onSuccess(resourceName);
        } else {
            cacheGuard.onFailure(resourceName, failure);
        }
    }

    private void closeQuietly(org.dw.cache.api.port.CacheLockToken lockToken) {
        if (lockToken == null) {
            return;
        }
        try {
            lockToken.close();
        } catch (RuntimeException ignored) {
        }
    }

    private CacheConfigurationException unsupportedReturnType(Method method) {
        return new CacheConfigurationException("QuickCache 不支持 Flux 返回类型",
                null, java.util.Map.of("method", method.toGenericString()));
    }

    private record LoadPermit<T>(boolean cachedHit, T cachedValue, org.dw.cache.api.port.CacheLockToken lockToken) {
        private static <T> LoadPermit<T> cached(T cachedValue) {
            return new LoadPermit<>(true, cachedValue, null);
        }

        private static <T> LoadPermit<T> locked(org.dw.cache.api.port.CacheLockToken lockToken) {
            return new LoadPermit<>(false, null, lockToken);
        }
    }
}
