package org.dw.cache.core;

import java.lang.reflect.Method;
import java.util.List;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.QuickCacheOperationType;

/**
 * 缓存调用适配器分发器。
 */
public class CacheOperationExecutor {

    @FunctionalInterface
    public interface InvocationCallback {

        Object proceed() throws Throwable;

    }

    private final List<CacheInvocationAdapter> adapters;

    public CacheOperationExecutor(List<CacheInvocationAdapter> adapters) {
        this.adapters = List.copyOf(adapters);
    }

    public Object executeCacheable(Method method, Object[] args, InvocationCallback callback,
            InvocationCallback refreshCallback) throws Throwable {
        return execute(
                new CacheInvocationContext(QuickCacheOperationType.CACHEABLE, method, args, callback, refreshCallback));
    }

    public Object executePut(Method method, Object[] args, InvocationCallback callback) throws Throwable {
        return execute(new CacheInvocationContext(QuickCacheOperationType.PUT, method, args, callback, callback));
    }

    public Object executeEvict(Method method, Object[] args, InvocationCallback callback) throws Throwable {
        return execute(new CacheInvocationContext(QuickCacheOperationType.EVICT, method, args, callback, callback));
    }

    private Object execute(CacheInvocationContext context) throws Throwable {
        List<CacheInvocationAdapter> matched = adapters.stream()
            .filter(adapter -> adapter.supports(context.method()))
            .toList();
        if (matched.size() != 1) {
            throw new CacheConfigurationException("缓存方法必须且只能匹配一个执行适配器", null,
                    java.util.Map.of("method", context.method().toGenericString(), "matched", matched.size()));
        }
        return matched.get(0).invoke(context);
    }

}
