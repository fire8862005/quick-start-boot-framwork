package org.dw.cache.reactive;

import reactor.core.publisher.Mono;

/** 响应式缓存回源函数。 */
@FunctionalInterface
public interface ReactiveCacheValueLoader<T> {

    Mono<T> load();

}
