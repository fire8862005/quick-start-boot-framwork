package org.dw.cache.api.port;

import org.dw.cache.api.model.CacheInvalidationEvent;

/**
 * 缓存失效广播端口。
 */
public interface CacheInvalidationBus {

    void publish(CacheInvalidationEvent event);

    void addListener(CacheInvalidationListener listener);

}
