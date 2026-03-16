package org.dw.cache.core.metadata;

import java.lang.reflect.Method;

import org.dw.cache.api.model.QuickCacheOperationType;

/**
 * 缓存操作静态描述。
 */
public record CacheOperationDescriptor(
        QuickCacheOperationType operationType,
        String cacheName,
        String keyExpression,
        String policyName,
        String conditionExpression,
        String unlessExpression,
        Method method,
        ReturnStyle returnStyle,
        Class<?> valueType
) {

    /**
     * 返回值风格。
     */
    public enum ReturnStyle {
        SYNC,
        COMPLETION_STAGE,
        MONO,
        FLUX
    }
}
