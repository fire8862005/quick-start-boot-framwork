package org.dw.cache.core;

import java.lang.reflect.Method;

/**
 * 缓存操作执行器兼容包装。
 */
public class CacheOperationExecutor {

    @FunctionalInterface
    public interface InvocationCallback {
        Object proceed() throws Throwable;
    }

    private final CacheInvocationPipeline cacheInvocationPipeline;

    public CacheOperationExecutor(CacheInvocationPipeline cacheInvocationPipeline) {
        this.cacheInvocationPipeline = cacheInvocationPipeline;
    }

    public Object executeCacheable(Method method,
                                   Object[] args,
                                   InvocationCallback callback,
                                   InvocationCallback refreshCallback) throws Throwable {
        return cacheInvocationPipeline.executeCacheable(method, args, callback, refreshCallback);
    }

    public Object executePut(Method method, Object[] args, InvocationCallback callback) throws Throwable {
        return cacheInvocationPipeline.executePut(method, args, callback);
    }

    public Object executeEvict(Method method, Object[] args, InvocationCallback callback) throws Throwable {
        return cacheInvocationPipeline.executeEvict(method, args, callback);
    }
}
