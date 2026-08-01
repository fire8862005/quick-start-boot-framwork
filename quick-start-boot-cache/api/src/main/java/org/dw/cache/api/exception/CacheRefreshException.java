package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 后台刷新异常。
 */
public class CacheRefreshException extends QuickCacheException {

    public CacheRefreshException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_REFRESH_ERROR", true, message, cause, context);
    }

}
