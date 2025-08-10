package org.dw.cache.core;

/**
 * 包装缓存值，后续可扩展版本号、逻辑过期时间、统计等。
 */
public class CacheValueWrapper<T> {

    private final T value;

    public CacheValueWrapper(T value) {
        this.value = value;
    }

    public T getValue() {
        return value;
    }
}

