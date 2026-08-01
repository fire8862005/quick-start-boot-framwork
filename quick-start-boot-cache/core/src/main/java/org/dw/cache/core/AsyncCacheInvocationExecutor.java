package org.dw.cache.core;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.core.guard.CacheGuard;

/**
 * CompletionStage 方法缓存执行器。
 */
public final class AsyncCacheInvocationExecutor implements CacheInvocationAdapter {

    private final DefaultQuickAsyncCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final CacheGuard cacheGuard;

    public AsyncCacheInvocationExecutor(DefaultQuickAsyncCacheGateway cacheGateway,
            CacheMetadataResolver metadataResolver, SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.cacheGuard = cacheGuard;
    }

    @Override
    public boolean supports(Method method) {
        return CompletionStage.class.isAssignableFrom(method.getReturnType());
    }

    @Override
    public Object invoke(CacheInvocationContext context) throws Throwable {
        CacheOperationDescriptor descriptor = descriptor(context);
        ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(), context.arguments(),
                null);
        if (!resolved.conditionMatched())
            return context.invocation().proceed();
        CompletionStage<Object> stage = switch (context.operationType()) {
            case CACHEABLE -> cacheable(context, resolved);
            case PUT -> invokeStage(context).thenCompose(value -> cacheGateway
                .put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value))
                .thenApply(ignored -> value));
            case EVICT -> invokeStage(context).thenCompose(
                    value -> cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()))
                        .thenApply(ignored -> value));
        };
        return stage.whenComplete((value, failure) -> {
            if (failure == null)
                cacheGuard.onSuccess(resolved.resourceName());
            else
                cacheGuard.onFailure(resolved.resourceName(), failure);
        });
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private CompletionStage<Object> cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        return (CompletionStage<Object>) cacheGateway.getOrLoad(
                new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(), resolved.valueType()),
                () -> invokeStage(context), () -> invokeRefreshStage(context),
                loaded -> valueEvaluator.shouldWriteToCache(resolved, context.method(), context.arguments(), loaded));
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
