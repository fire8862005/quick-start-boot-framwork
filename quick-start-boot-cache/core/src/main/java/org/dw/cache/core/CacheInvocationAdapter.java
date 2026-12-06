package org.dw.cache.core;

import java.lang.reflect.Method;

import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.core.metadata.CacheOperationDescriptor;

/**
 * 按方法返回模型选择缓存执行链的适配器。
 */
public interface CacheInvocationAdapter {

    boolean supports(Method method);

    Object invoke(CacheInvocationContext context) throws Throwable;

    /**
     * 启动期校验当前适配器对应执行模型的注解扩展能力与端口完整性。
     */
    default void validate(CacheOperationDescriptor descriptor, CachePolicyDefinition policy) {
    }

}
