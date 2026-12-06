package org.dw.cache.reactive;

import org.dw.cache.api.model.CacheInvalidationEvent;

import reactor.core.publisher.Mono;

/**
 * 原生非阻塞响应式失效广播端口。
 */
public interface ReactiveCacheInvalidationBus {

    Mono<Void> publish(CacheInvalidationEvent event);

}
