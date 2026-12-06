package org.dw.cache.api.gateway;

import java.util.function.Predicate;

import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.CacheValueLoader;

/**
 * 同步注解高级执行扩展 SPI。
 * <p>
 * 当 {@code @QuickCacheable} 声明了 {@code unless} 或策略开启逻辑过期后台刷新时，注解执行器要求同步网关实现该扩展接口；
 * 未实现时启动期与运行期均显式快速失败，避免静默丢弃语义。
 */
public interface CacheableExecutionSupport extends QuickCacheGateway {

    <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader, CacheValueLoader<T> refreshLoader,
            Predicate<T> cacheDecision);

}
