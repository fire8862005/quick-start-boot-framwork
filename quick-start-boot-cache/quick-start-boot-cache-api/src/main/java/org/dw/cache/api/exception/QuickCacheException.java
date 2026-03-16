package org.dw.cache.api.exception;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 缓存统一异常基类。
 */
public class QuickCacheException extends RuntimeException {

    private final String errorCode;
    private final boolean retryable;
    private final Map<String, Object> context;

    public QuickCacheException(String errorCode,
                               boolean retryable,
                               String message,
                               Throwable cause,
                               Map<String, Object> context) {
        super(message, cause);
        this.errorCode = errorCode;
        this.retryable = retryable;
        this.context = context == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(context));
    }

    public String getErrorCode() {
        return errorCode;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public Map<String, Object> getContext() {
        return context;
    }
}
