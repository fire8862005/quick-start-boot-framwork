package org.dw.cache.api.port;

/**
 * 缓存回源加载器。
 *
 * @param <T> 值类型
 */
@FunctionalInterface
public interface CacheValueLoader<T> {

    T load();

}
