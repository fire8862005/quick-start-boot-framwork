package org.dw.cache.reactive;

import java.util.function.Predicate;

import org.dw.cache.api.model.QuickCacheLoadRequest;

import reactor.core.publisher.Mono;

/**
 * 响应式注解高级执行扩展 SPI。
 * <p>
 * 当返回 {@link Mono} 的 {@code @QuickCacheable} 声明了 {@code unless} 或策略开启逻辑过期后台刷新时，
 * 注解执行器要求响应式网关实现该扩展接口。
 */
public interface ReactiveCacheableExecutionSupport extends QuickReactiveCacheGateway {

    <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            ReactiveCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision);

}
