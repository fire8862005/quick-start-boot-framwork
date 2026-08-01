package org.dw.cache.api.gateway;

import java.util.Optional;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.AsyncCacheValueLoader;

/**
 * 面向业务的异步缓存出口。
 */
public interface QuickAsyncCacheGateway {

    <T> CompletionStage<Optional<T>> get(QuickCacheGetRequest<T> request);

    <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader);

    <T> CompletionStage<Void> put(QuickCachePutRequest<T> request);

    CompletionStage<Void> evict(QuickCacheEvictRequest request);

}
