package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 配置错误异常。
 */
public class CacheConfigurationException extends QuickCacheException {

    public CacheConfigurationException(String message) {
        this(message, null, Map.of());
    }

    public CacheConfigurationException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_CONFIGURATION_ERROR", false, message, cause, context);
    }

}
