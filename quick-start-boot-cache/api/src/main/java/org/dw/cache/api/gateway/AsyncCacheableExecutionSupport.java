package org.dw.cache.api.gateway;

import java.util.concurrent.CompletionStage;
import java.util.function.Predicate;

import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.AsyncCacheValueLoader;

/**
 * 异步注解高级执行扩展 SPI。
 * <p>
 * 当返回 {@link CompletionStage} 的 {@code @QuickCacheable} 声明了 {@code unless}
 * 或策略开启逻辑过期后台刷新时， 注解执行器要求异步网关实现该扩展接口。
 */
public interface AsyncCacheableExecutionSupport extends QuickAsyncCacheGateway {

    <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader,
            AsyncCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision);

}
