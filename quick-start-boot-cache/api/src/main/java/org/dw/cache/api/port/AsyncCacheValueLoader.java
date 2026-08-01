package org.dw.cache.api.port;

import java.util.concurrent.CompletionStage;

/**
 * 异步缓存回源函数。
 */
@FunctionalInterface
public interface AsyncCacheValueLoader<T> {

    CompletionStage<T> load();

}
