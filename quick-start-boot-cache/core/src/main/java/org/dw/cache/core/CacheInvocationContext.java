package org.dw.cache.core;

import java.lang.reflect.Method;

import org.dw.cache.api.model.QuickCacheOperationType;

/**
 * 缓存方法调用上下文。
 */
public record CacheInvocationContext(QuickCacheOperationType operationType, Method method, Object[] arguments,
        CacheOperationExecutor.InvocationCallback invocation,
        CacheOperationExecutor.InvocationCallback refreshInvocation) {
}
