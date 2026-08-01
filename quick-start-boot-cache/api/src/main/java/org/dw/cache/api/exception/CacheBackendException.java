package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 后端存储异常。
 */
public class CacheBackendException extends QuickCacheException {

    public CacheBackendException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_BACKEND_ERROR", true, message, cause, context);
    }

}
