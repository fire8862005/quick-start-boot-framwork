package org.dw.cache.reactive;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;

import reactor.core.publisher.Mono;

/** 面向业务的响应式缓存出口。 */
public interface QuickReactiveCacheGateway {

    <T> Mono<T> get(QuickCacheGetRequest<T> request);

    <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader);

    <T> Mono<Void> put(QuickCachePutRequest<T> request);

    Mono<Void> evict(QuickCacheEvictRequest request);

}
