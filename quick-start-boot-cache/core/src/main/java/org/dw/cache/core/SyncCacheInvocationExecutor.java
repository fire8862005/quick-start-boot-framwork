package org.dw.cache.core;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.gateway.CacheableExecutionSupport;
import org.dw.cache.api.gateway.QuickCacheGateway;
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
 * 同步方法缓存执行器。
 */
public final class SyncCacheInvocationExecutor implements CacheInvocationAdapter {

    private final QuickCacheGateway cacheGateway;

    private final CacheMetadataResolver metadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final CacheGuard cacheGuard;

    private final CachePolicyResolver policyResolver;

    public SyncCacheInvocationExecutor(QuickCacheGateway cacheGateway, CacheMetadataResolver metadataResolver,
            SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard) {
        this(cacheGateway, metadataResolver, valueEvaluator, cacheGuard, null);
    }

    public SyncCacheInvocationExecutor(QuickCacheGateway cacheGateway, CacheMetadataResolver metadataResolver,
            SpelValueEvaluator valueEvaluator, CacheGuard cacheGuard, CachePolicyResolver policyResolver) {
        this.cacheGateway = cacheGateway;
        this.metadataResolver = metadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.cacheGuard = cacheGuard;
        this.policyResolver = policyResolver;
    }

    @Override
    public boolean supports(Method method) {
        return CacheMetadataResolver.resolveReturnStyle(method) == CacheOperationDescriptor.ReturnStyle.SYNC;
    }

    @Override
    public void validate(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        if (descriptor.operationType() == QuickCacheOperationType.CACHEABLE
                && requiresExecutionSupport(descriptor, policy)
                && !(cacheGateway instanceof CacheableExecutionSupport)) {
            throw new CacheConfigurationException(
                    "自定义同步 QuickCacheGateway 未实现 CacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                    Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
        }
        if (cacheGateway instanceof DefaultQuickCacheGateway defaultGateway) {
            if (policy.isRemoteEnabled() && !defaultGateway.hasRemoteStore()) {
                throw new CacheConfigurationException("同步缓存方法引用了远程策略，但未装配可用的 RemoteCacheStore", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
            if (policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !defaultGateway.hasInvalidationBus()) {
                throw new CacheConfigurationException("同步缓存方法引用了失效广播策略，但未装配可用的 CacheInvalidationBus", null,
                        Map.of("method", descriptor.method().toGenericString(), "policy", policy.getName()));
            }
        }
    }

    @Override
    public Object invoke(CacheInvocationContext context) throws Throwable {
        CacheOperationDescriptor descriptor = descriptor(context);
        if (context.operationType() == QuickCacheOperationType.CACHEABLE) {
            ResolvedCacheOperation resolved = valueEvaluator.resolve(descriptor, context.method(), context.arguments(),
                    null);
            if (!resolved.conditionMatched()) {
                return context.invocation().proceed();
            }
            return cacheable(context, resolved);
        }
        if (!valueEvaluator.evaluateCondition(descriptor, context.method(), context.arguments())) {
            return context.invocation().proceed();
        }
        return switch (context.operationType()) {
            case PUT -> put(context, descriptor);
            case EVICT -> evict(context, descriptor);
            case CACHEABLE -> throw new IllegalStateException("不可达分支");
        };
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Object cacheable(CacheInvocationContext context, ResolvedCacheOperation resolved) {
        QuickCacheLoadRequest request = new QuickCacheLoadRequest(resolved.cacheKey(), resolved.policyName(),
                resolved.valueType());
        CachePolicyDefinition policy = policyResolver == null ? null : policyResolver.resolve(resolved.policyName());
        boolean advanced = requiresExecutionSupport(resolved.descriptor(), policy);
        try {
            Object value;
            if (!advanced) {
                value = cacheGateway.getOrLoad(request, () -> proceedUnchecked(context.invocation()));
            }
            else if (cacheGateway instanceof CacheableExecutionSupport support) {
                value = support.getOrLoad(request, () -> proceedUnchecked(context.invocation()),
                        () -> proceedUnchecked(context.refreshInvocation()), loaded -> valueEvaluator
                            .shouldWriteToCache(resolved, context.method(), context.arguments(), loaded));
            }
            else {
                throw new CacheConfigurationException(
                        "自定义同步 QuickCacheGateway 未实现 CacheableExecutionSupport，不支持 unless 或逻辑过期刷新", null,
                        Map.of("method", context.method().toGenericString(), "policy", resolved.policyName()));
            }
            cacheGuard.onSuccess(resolved.resourceName());
            return value;
        }
        catch (RuntimeException failure) {
            cacheGuard.onFailure(resolved.resourceName(), failure);
            throw failure;
        }
    }

    private Object proceedUnchecked(CacheOperationExecutor.InvocationCallback callback) {
        try {
            return callback.proceed();
        }
        catch (Throwable throwable) {
            if (throwable instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (throwable instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(throwable);
        }
    }

    private boolean requiresExecutionSupport(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
        boolean hasUnless = descriptor.unlessExpression() != null && !descriptor.unlessExpression().isBlank();
        boolean hasLogicalRefresh = policy != null && policy.getLogicalExpireAfter() != null
                && !policy.getLogicalExpireAfter().isZero() && !policy.getLogicalExpireAfter().isNegative();
        return hasUnless || hasLogicalRefresh;
    }

    private Object put(CacheInvocationContext context, CacheOperationDescriptor descriptor) throws Throwable {
        String resourceName = resourceName(context.method());
        if (!cacheGuard.allow(resourceName)) {
            return context.invocation().proceed();
        }
        try {
            Object value = context.invocation().proceed();
            ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                    context.arguments(), value);
            cacheGateway.put(new QuickCachePutRequest<>(resolved.cacheKey(), resolved.policyName(), value));
            cacheGuard.onSuccess(resourceName);
            return value;
        }
        catch (Throwable failure) {
            cacheGuard.onFailure(resourceName, failure);
            throw failure;
        }
    }

    private Object evict(CacheInvocationContext context, CacheOperationDescriptor descriptor) throws Throwable {
        String resourceName = resourceName(context.method());
        if (!cacheGuard.allow(resourceName)) {
            return context.invocation().proceed();
        }
        try {
            Object value = context.invocation().proceed();
            ResolvedCacheOperation resolved = valueEvaluator.resolveWithResult(descriptor, context.method(),
                    context.arguments(), value);
            cacheGateway.evict(new QuickCacheEvictRequest(resolved.cacheKey(), resolved.policyName()));
            cacheGuard.onSuccess(resourceName);
            return value;
        }
        catch (Throwable failure) {
            cacheGuard.onFailure(resourceName, failure);
            throw failure;
        }
    }

    private String resourceName(Method method) {
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }

    private CacheOperationDescriptor descriptor(CacheInvocationContext context) {
        return switch (context.operationType()) {
            case CACHEABLE -> metadataResolver.resolveCacheable(context.method());
            case PUT -> metadataResolver.resolvePut(context.method());
            case EVICT -> metadataResolver.resolveEvict(context.method());
        };
    }

}
