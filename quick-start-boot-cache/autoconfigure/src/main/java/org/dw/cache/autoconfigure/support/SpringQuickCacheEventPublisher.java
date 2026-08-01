package org.dw.cache.autoconfigure.support;

import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 基于 Spring 事件总线的缓存事件发布器。
 */
public class SpringQuickCacheEventPublisher implements QuickCacheEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    public SpringQuickCacheEventPublisher(ApplicationEventPublisher applicationEventPublisher) {
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Override
    public void publish(QuickCacheEvent event) {
        applicationEventPublisher.publishEvent(event);
    }

}
