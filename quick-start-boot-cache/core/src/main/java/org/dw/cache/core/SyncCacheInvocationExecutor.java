package org.dw.cache.core;

import java.lang.reflect.Method;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;

/**
 * 同步方法缓存执行器。
 */
public final class SyncCacheInvocationExecutor implements CacheInvocationAdapter {

    private final DefaultQuickCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final CacheGuard cacheGuard;

    public SyncCacheInvocationExecutor(DefaultQuickCacheGateway cacheGateway, CacheMetadataResolver metadataResolver,
            SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.cacheGuard = cacheGuard;
    }

    @Override
    public boolean supports(Method method) {
        return !CompletionStage.class.isAssignableFrom(method.getReturnType())
                && !method.getReturnType().getName().equals("reactor.core.publisher.Mono")
                && !method.getReturnType().getName().equals("reactor.core.publisher.Flux");
    }

    @Override
    public Object invoke(CacheInvocationContext context) throws Throwable {
        CacheOperationDescriptor descriptor = descriptor(context);
        ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(), context.arguments(),
                null);
        if (!resolved.conditionMatched()) {
            return context.invocation().proceed();
        }
        return switch (context.operationType()) {
            case CACHEABLE -> cacheable(context, resolved);
            case PUT -> put(context, resolved);
            case EVICT -> evict(context, resolved);
        };
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Object cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        try {
            Object value = cacheGateway.getOrLoad(
                    new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(), resolved.valueType()), () -> {
                        try {
                            return context.invocation().proceed();
                        }
                        catch (Throwable throwable) {
                            throw new RuntimeException(throwable);
                        }
                    }, () -> {
                        try {
                            return context.refreshInvocation().proceed();
                        }
                        catch (Throwable throwable) {
                            throw new RuntimeException(throwable);
                        }
                    }, loaded -> valueEvaluator.shouldWriteToCache(resolved, context.method(), context.arguments(),
                            loaded));
            cacheGuard.onSuccess(resolved.resourceName());
            return value;
        }
        catch (RuntimeException failure) {
            cacheGuard.onFailure(resolved.resourceName(), failure);
            throw failure;
        }
    }

    private Object put(CacheInvocationContext context, ResolvedCacheOperation resolved) throws Throwable {
        if (!cacheGuard.allow(resolved.resourceName())) {
            return context.invocation().proceed();
        }
        try {
            Object value = context.invocation().proceed();
            cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
            cacheGuard.onSuccess(resolved.resourceName());
            return value;
        }
        catch (Throwable failure) {
            cacheGuard.onFailure(resolved.resourceName(), failure);
            throw failure;
        }
    }

    private Object evict(CacheInvocationContext context, ResolvedCacheOperation resolved) throws Throwable {
        if (!cacheGuard.allow(resolved.resourceName())) {
            return context.invocation().proceed();
        }
        try {
            Object value = context.invocation().proceed();
            cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()));
            cacheGuard.onSuccess(resolved.resourceName());
            return value;
        }
        catch (Throwable failure) {
            cacheGuard.onFailure(resolved.resourceName(), failure);
            throw failure;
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
