package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 分布式锁异常。
 */
public class CacheLockException extends QuickCacheException {

    public CacheLockException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_LOCK_ERROR", true, message, cause, context);
    }

}
