package org.dw.cache.autoconfigure.support;

import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.port.CacheFailureHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 默认缓存失败处理器。
 */
public class DefaultCacheFailureHandler implements CacheFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(DefaultCacheFailureHandler.class);

    private final ApplicationEventPublisher applicationEventPublisher;

    public DefaultCacheFailureHandler(ApplicationEventPublisher applicationEventPublisher) {
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Override
    public void handle(CacheFailure failure) {
        log.warn("QuickCache 处理失败: operation={}, cacheName={}, entryKey={}, stage={}, recoverable={}, message={}",
                failure.operationType(),
                failure.cacheKey() == null ? "" : failure.cacheKey().cacheName(),
                failure.cacheKey() == null ? "" : failure.cacheKey().entryKey(),
                failure.stage(),
                failure.recoverable(),
                failure.cause() == null ? "" : failure.cause().getMessage(),
                failure.cause());
        if (applicationEventPublisher != null) {
            applicationEventPublisher.publishEvent(failure);
        }
    }
}
