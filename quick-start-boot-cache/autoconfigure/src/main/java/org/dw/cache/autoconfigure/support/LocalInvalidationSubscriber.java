package org.dw.cache.autoconfigure.support;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;

/**
 * 本地缓存失效订阅器。
 */
public class LocalInvalidationSubscriber {

    public LocalInvalidationSubscriber(String instanceId, CacheInvalidationBus invalidationBus,
            CacheStore localCacheStore) {
        invalidationBus.addListener(event -> handle(instanceId, localCacheStore, event));
    }

    private void handle(String instanceId, CacheStore localCacheStore, CacheInvalidationEvent event) {
        if (event == null || event.storageKey() == null) {
            return;
        }
        if (instanceId.equals(event.sourceId())) {
            return;
        }
        localCacheStore.evict(event.storageKey());
    }

}
