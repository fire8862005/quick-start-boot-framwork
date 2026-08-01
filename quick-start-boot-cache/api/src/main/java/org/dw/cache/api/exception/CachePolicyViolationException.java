package org.dw.cache.api.exception;

import java.util.Map;

/**
 * 策略准入异常。
 */
public class CachePolicyViolationException extends QuickCacheException {

    public CachePolicyViolationException(String message, Throwable cause, Map<String, Object> context) {
        super("CACHE_POLICY_VIOLATION", false, message, cause, context);
    }

}
