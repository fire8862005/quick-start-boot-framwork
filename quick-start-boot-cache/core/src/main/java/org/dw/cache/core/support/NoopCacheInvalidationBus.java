package org.dw.cache.core.support;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;

/**
 * 空实现失效总线。
 */
public class NoopCacheInvalidationBus implements CacheInvalidationBus {

    @Override
    public void publish(CacheInvalidationEvent event) {
        // no-op
    }

    @Override
    public void addListener(CacheInvalidationListener listener) {
        // no-op
    }

}
