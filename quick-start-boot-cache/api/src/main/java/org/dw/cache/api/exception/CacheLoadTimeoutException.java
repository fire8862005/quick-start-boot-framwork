package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 业务回源超过策略时限。
 */
public final class CacheLoadTimeoutException extends QuickCacheException {

    public CacheLoadTimeoutException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_LOAD_TIMEOUT", true, message, cause, context);
    }

}
