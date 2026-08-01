package org.dw.cache.api.gateway;

import java.util.Optional;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheValueLoader;

/**
 * 面向业务的统一缓存出口。
 */
public interface QuickCacheGateway {

    /**
     * 读取缓存，不回源。
     */
    <T> Optional<T> get(QuickCacheGetRequest<T> request);

    /**
     * 读透缓存，miss 时通过 loader 回源。
     */
    <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader);

    /**
     * 写透缓存。
     */
    <T> void put(QuickCachePutRequest<T> request);

    /**
     * 删除缓存。
     */
    void evict(QuickCacheEvictRequest request);

}
