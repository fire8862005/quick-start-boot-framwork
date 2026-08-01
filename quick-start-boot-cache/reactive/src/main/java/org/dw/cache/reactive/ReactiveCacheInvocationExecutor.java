package org.dw.cache.reactive;

import java.lang.reflect.Method;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.CacheInvocationContext;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;

import reactor.core.publisher.Mono;

/**
 * Mono 方法缓存执行器。
 */
public final class ReactiveCacheInvocationExecutor implements CacheInvocationAdapter {

    private final DefaultQuickReactiveCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    public ReactiveCacheInvocationExecutor(DefaultQuickReactiveCacheGateway cacheGateway,
            CacheMetadataResolver metadataResolver, SpelValueEvaluator valueEvaluator) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
    }

    @Override
    public boolean supports(Method method) {
        return method.getReturnType().getName().equals("reactor.core.publisher.Mono");
    }

    @Override
    public Object invoke(CacheInvocationContext context) {
        return Mono.defer(() -> {
            CacheOperationDescriptor descriptor = descriptor(context);
            ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(), context.arguments(),
                    null);
            if (!resolved.conditionMatched())
                return invokeSource(context);
            return switch (context.operationType()) {
                case CACHEABLE -> cacheable(context, resolved);
                case PUT -> invokeSource(context).flatMap(value -> cacheGateway
                    .put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value))
                    .thenReturn(value));
                case EVICT -> invokeSource(context).flatMap(value -> cacheGateway
                    .evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()))
                    .thenReturn(value));
            };
        });
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Mono<Object> cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        return (Mono<Object>) cacheGateway.getOrLoad(
                new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(), resolved.valueType()),
                () -> invokeSource(context), () -> invokeRefreshSource(context),
                loaded -> valueEvaluator.shouldWriteToCache(resolved, context.method(), context.arguments(), loaded));
    }

    @SuppressWarnings("unchecked")
    private Mono<Object> invokeRefreshSource(CacheInvocationContext context) {
        return Mono.defer(() -> {
            try {
                return (Mono<Object>) context.refreshInvocation().proceed();
            }
            catch (Throwable failure) {
                return Mono.error(failure);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private Mono<Object> invokeSource(CacheInvocationContext context) {
        return Mono.defer(() -> {
            try {
                return (Mono<Object>) context.invocation().proceed();
            }
            catch (Throwable failure) {
                return Mono.error(failure);
            }
        });
    }

    private CacheOperationDescriptor descriptor(CacheInvocationContext context) {
        return switch (context.operationType()) {
            case CACHEABLE -> metadataResolver.resolveCacheable(context.method());
            case PUT -> metadataResolver.resolvePut(context.method());
            case EVICT -> metadataResolver.resolveEvict(context.method());
        };
    }

}
