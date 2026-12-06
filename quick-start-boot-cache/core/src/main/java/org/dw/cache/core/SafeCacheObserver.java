package org.dw.cache.core;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.QuickCacheEventPublisher;

/**
 * 观测回调安全边界包装器。
 * <p>
 * 仅隔离观测回调抛出的 {@link RuntimeException}，不中断或改写主流程；{@link Error} 不捕获，正常向上传播。
 */
public final class SafeCacheObserver {

    private static final Log log = LogFactory.getLog(SafeCacheObserver.class);

    private final QuickCacheEventPublisher eventPublisher;

    private final CacheFailureHandler failureHandler;

    public SafeCacheObserver(QuickCacheEventPublisher eventPublisher, CacheFailureHandler failureHandler) {
        this.eventPublisher = eventPublisher;
        this.failureHandler = failureHandler;
    }

    public void publish(QuickCacheEvent event) {
        if (eventPublisher == null || event == null) {
            return;
        }
        try {
            eventPublisher.publish(event);
        }
        catch (RuntimeException exception) {
            log.warn("QuickCache 事件观测回调执行异常，已隔离不影响主流程: type=" + event.type() + ", stage=" + event.detail(), exception);
        }
    }

    public void handleFailure(CacheFailure failure) {
        if (failureHandler == null || failure == null) {
            return;
        }
        try {
            failureHandler.handle(failure);
        }
        catch (RuntimeException exception) {
            log.warn("QuickCache 失败处理器执行异常，已隔离不影响主流程: operation=" + failure.operationType() + ", stage="
                    + failure.stage(), exception);
        }
    }

}
