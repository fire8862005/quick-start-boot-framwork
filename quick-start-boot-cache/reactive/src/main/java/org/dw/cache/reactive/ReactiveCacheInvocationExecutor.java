package org.dw.cache.reactive;

import java.lang.reflect.Method;
import java.util.Map;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.CacheInvocationContext;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.ResolvedCacheOperation;
import org.dw.cache.core.metadata.SpelValueEvaluator;

import reactor.core.publisher.Mono;

/**
 * Mono 方法缓存执行器。
 */
public final class ReactiveCacheInvocationExecutor implements CacheInvocationAdapter {

    private final QuickReactiveCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final CachePolicyResolver policyResolver;

    public ReactiveCacheInvocationExecutor(QuickReactiveCacheGateway cacheGateway,
            CacheMetadataResolver metadataResolver, SpelValueEvaluator valueEvaluator) {
        this(cacheGateway, metadataResolver, valueEvaluator, null);
    }

    public ReactiveCacheInvocationExecutor(QuickReactiveCacheGateway cacheGateway,
            CacheMetadataResolver metadataResolver, SpelValueEvaluator valueEvaluator,
            CachePolicyResolver policyResolver) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.policyResolver = policyResolver;
    }

    @Override
    public boolean supports(Method method) {
        return method.getReturnType().getName().equals("reactor.core.publisher.Mono");
    }

    @Override
    public void validate(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        if (descriptor.operationType() == QuickCacheOperationType.CACHEABLE
                && requiresExecutionSupport(descriptor, policy)
                && !(cacheGateway instanceof ReactiveCacheableExecutionSupport)) {
            throw new CacheConfigurationException(
                    "自定义响应式 QuickReactiveCacheGateway 未实现 ReactiveCacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                    Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
        }
        if (cacheGateway instanceof DefaultQuickReactiveCacheGateway defaultGateway) {
            if (policy.isRemoteEnabled() && !defaultGateway.hasRemoteStore()) {
                throw new CacheConfigurationException("响应式缓存方法引用了远程策略，但未装配可用的 ReactiveCacheStore", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
            if (policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !defaultGateway.hasInvalidationBus()) {
                throw new CacheConfigurationException("响应式缓存方法引用了失效广播策略，但未装配可用的 CacheInvalidationBus", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
        }
    }

    @Override
    public Object invoke(CacheInvocationContext context) {
        return Mono.defer(() -> {
            CacheOperationDescriptor descriptor = descriptor(context);
            if (context.operationType() == QuickCacheOperationType.CACHEABLE) {
                ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(),
                        context.arguments(), null);
                if (!resolved.conditionMatched()) {
                    return invokeSource(context);
                }
                return cacheable(context, resolved);
            }
            if (!valueEvaluator.evaluateCondition(descriptor, context.method(), context.arguments())) {
                return invokeSource(context);
            }
            return switch (context.operationType()) {
                case PUT -> executePut(context, descriptor);
                case EVICT -> executeEvict(context, descriptor);
                case CACHEABLE -> throw new IllegalStateException("不可达分支");
            };
        });
    }

    private Mono<Object> executePut(CacheInvocationContext context, CacheOperationDescriptor descriptor) {
        java.util.concurrent.atomic.AtomicReference<Object> holder = new java.util.concurrent.atomic.AtomicReference<>();
        return invokeSource(context).doOnNext(holder::set).then(Mono.defer(() -> {
            Object value = holder.get();
            ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                    context.arguments(), value);
            return cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value))
                .then(value == null ? Mono.empty() : Mono.just(value));
        }));
    }

    private Mono<Object> executeEvict(CacheInvocationContext context, CacheOperationDescriptor descriptor) {
        java.util.concurrent.atomic.AtomicReference<Object> holder = new java.util.concurrent.atomic.AtomicReference<>();
        return invokeSource(context).doOnNext(holder::set).then(Mono.defer(() -> {
            Object value = holder.get();
            ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                    context.arguments(), value);
            return cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()))
                .then(value == null ? Mono.empty() : Mono.just(value));
        }));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Mono<Object> cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        QuickCacheLoadRequest request = new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(),
                resolved.valueType());
        CachePolicyDefinition policy = policyResolver == null ? null : policyResolver.resolve(resolved.policyName());
        boolean advanced = requiresExecutionSupport(resolved.descriptor(), policy);
        if (!advanced) {
            return (Mono<Object>) cacheGateway.getOrLoad(request, () -> invokeSource(context));
        }
        if (cacheGateway instanceof ReactiveCacheableExecutionSupport support) {
            return (Mono<Object>) support.getOrLoad(request, () -> invokeSource(context),
                    () -> invokeRefreshSource(context), loaded -> valueEvaluator.shouldWriteToCache(resolved,
                            context.method(), context.arguments(), loaded));
        }
        return Mono.error(new CacheConfigurationException(
                "自定义响应式 QuickReactiveCacheGateway 未实现 ReactiveCacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                Map.of("method", context.method().toGenericString(), "policy", resolved.policyName())));
    }

    private boolean requiresExecutionSupport(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        boolean hasUnless = descriptor.unlessExpression() != null && !descriptor.unlessExpression().isBlank();
        boolean hasLogicalRefresh = policy != null && policy.getLogicalExpireAfter() != null
                && !policy.getLogicalExpireAfter().isZero() && !policy.getLogicalExpireAfter().isNegative();
        return hasUnless || hasLogicalRefresh;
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
