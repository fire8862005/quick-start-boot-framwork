package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 序列化异常。
 */
public class CacheSerializationException extends QuickCacheException {

    public CacheSerializationException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_SERIALIZATION_ERROR", false, message, cause, context);
    }

}
