package org.dw.cache.api.port;

import org.dw.cache.api.model.CacheInvalidationEvent;

/**
 * 缓存失效监听器。
 */
@FunctionalInterface
public interface CacheInvalidationListener {

    void onInvalidate(CacheInvalidationEvent event);

}
