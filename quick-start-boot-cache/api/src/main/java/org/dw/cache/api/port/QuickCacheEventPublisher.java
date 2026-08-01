package org.dw.cache.api.port;

import org.dw.cache.api.model.QuickCacheEvent;

/**
 * 缓存事件发布端口。
 */
public interface QuickCacheEventPublisher {

    void publish(QuickCacheEvent event);

}
