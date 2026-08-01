package org.dw.cache.core;

import java.lang.reflect.Method;

/**
 * 按方法返回模型选择缓存执行链的适配器。
 */
public interface CacheInvocationAdapter {

    boolean supports(Method method);

    Object invoke(CacheInvocationContext context) throws Throwable;

}
