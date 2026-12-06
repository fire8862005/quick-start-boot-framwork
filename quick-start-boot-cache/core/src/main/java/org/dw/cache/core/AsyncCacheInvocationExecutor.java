package org.dw.cache.core;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.gateway.AsyncCacheableExecutionSupport;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;

/**
 * CompletionStage 方法缓存执行器。
 */
public final class AsyncCacheInvocationExecutor implements CacheInvocationAdapter {

    private final QuickAsyncCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final CacheGuard cacheGuard;

    private final CachePolicyResolver policyResolver;

    public AsyncCacheInvocationExecutor(QuickAsyncCacheGateway cacheGateway, CacheMetadataResolver metadataResolver,
            SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard) {
        this(cacheGateway, metadataResolver, valueEvaluator, cacheGuard, null);
    }

    public AsyncCacheInvocationExecutor(QuickAsyncCacheGateway cacheGateway, CacheMetadataResolver metadataResolver,
            SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard, CachePolicyResolver policyResolver) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.cacheGuard = cacheGuard;
        this.policyResolver = policyResolver;
    }

    @Override
    public boolean supports(Method method) {
        return CompletionStage.class.isAssignableFrom(method.getReturnType());
    }

    @Override
    public void validate(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        if (descriptor.operationType() == QuickCacheOperationType.CACHEABLE
                && requiresExecutionSupport(descriptor, policy)
                && !(cacheGateway instanceof AsyncCacheableExecutionSupport)) {
            throw new CacheConfigurationException(
                    "自定义异步 QuickAsyncCacheGateway 未实现 AsyncCacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                    Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
        }
        if (cacheGateway instanceof DefaultQuickAsyncCacheGateway defaultGateway) {
            if (policy.isRemoteEnabled() && !defaultGateway.hasRemoteStore()) {
                throw new CacheConfigurationException("异步缓存方法引用了远程策略，但未装配可用的 AsyncCacheStore", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
            if (policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !defaultGateway.hasInvalidationBus()) {
                throw new CacheConfigurationException("异步缓存方法引用了失效广播策略，但未装配可用的 CacheInvalidationBus", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
        }
    }

    @Override
    public Object invoke(CacheInvocationContext context) throws Throwable {
        CacheOperationDescriptor descriptor = descriptor(context);
        String resourceName = context.method().getDeclaringClass().getName() + "#" + context.method().getName();
        CompletionStage<Object> stage;
        if (context.operationType() == QuickCacheOperationType.CACHEABLE) {
            ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(), context.arguments(),
                    null);
            if (!resolved.conditionMatched()) {
                return context.invocation().proceed();
            }
            stage = cacheable(context, resolved);
        }
        else {
            if (!valueEvaluator.evaluateCondition(descriptor, context.method(), context.arguments())) {
                return context.invocation().proceed();
            }
            stage = switch (context.operationType()) {
                case PUT -> invokeStage(context).thenCompose(value -> {
                    ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                            context.arguments(), value);
                    return cacheGateway
                        .put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value))
                        .thenApply(ignored -> value);
                });
                case EVICT -> invokeStage(context).thenCompose(value -> {
                    ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                            context.arguments(), value);
                    return cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()))
                        .thenApply(ignored -> value);
                });
                case CACHEABLE -> throw new IllegalStateException("不可达分支");
            };
        }
        return stage.whenComplete((value, failure) -> {
            if (failure == null) {
                cacheGuard.onSuccess(resourceName);
            }
            else {
                cacheGuard.onFailure(resourceName, failure);
            }
        });
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private CompletionStage<Object> cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        QuickCacheLoadRequest request = new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(),
                resolved.valueType());
        CachePolicyDefinition policy = policyResolver == null ? null : policyResolver.resolve(resolved.policyName());
        boolean advanced = requiresExecutionSupport(resolved.descriptor(), policy);
        if (!advanced) {
            return (CompletionStage<Object>) cacheGateway.getOrLoad(request, () -> invokeStage(context));
        }
        if (cacheGateway instanceof AsyncCacheableExecutionSupport support) {
            return (CompletionStage<Object>) support.getOrLoad(request, () -> invokeStage(context),
                    () -> invokeRefreshStage(context), loaded -> valueEvaluator.shouldWriteToCache(resolved,
                            context.method(), context.arguments(), loaded));
        }
        return CompletableFuture.failedStage(new CacheConfigurationException(
                "自定义异步 QuickAsyncCacheGateway 未实现 AsyncCacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                Map.of("method", context.method().toGenericString(), "policy", resolved.policyName())));
    }

    private boolean requiresExecutionSupport(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        boolean hasUnless = descriptor.unlessExpression() != null && !descriptor.unlessExpression().isBlank();
        boolean hasLogicalRefresh = policy != null && policy.getLogicalExpireAfter() != null
                && !policy.getLogicalExpireAfter().isZero() && !policy.getLogicalExpireAfter().isNegative();
        return hasUnless || hasLogicalRefresh;
    }

    @SuppressWarnings("unchecked")
    private CompletionStage<Object> invokeRefreshStage(CacheInvocationContext context) {
        try {
            return (CompletionStage<Object>) context.refreshInvocation().proceed();
        }
        catch (Throwable failure) {
            return CompletableFuture.failedStage(failure);
        }
    }

    @SuppressWarnings("unchecked")
    private CompletionStage<Object> invokeStage(CacheInvocationContext context) {
        try {
            return (CompletionStage<Object>) context.invocation().proceed();
        }
        catch (Throwable failure) {
            return CompletableFuture.failedStage(failure);
        }
    }

    private CacheOperationDescriptor descriptor(CacheInvocationContext context) {
        return switch (context.operationType()) {
            case CACHEABLE -> metadataResolver.resolveCacheable(context.method());
            case PUT -> metadataResolver.resolvePut(context.method());
            case EVICT -> metadataResolver.resolveEvict(context.method());
        };
    }

}
