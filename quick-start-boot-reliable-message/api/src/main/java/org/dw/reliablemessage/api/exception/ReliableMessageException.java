package org.dw.reliablemessage.api.exception;

import java.util.Collections;
import java.util.Map;

/**
 * 可靠消息统一异常。
 */
public class ReliableMessageException extends RuntimeException {

    private final String code;
    private final boolean retryable;
    private final Map<String, Object> context;

    public ReliableMessageException(String code, String message) {
        this(code, message, null, false, Collections.emptyMap());
    }

    public ReliableMessageException(String code, String message, Throwable cause) {
        this(code, message, cause, false, Collections.emptyMap());
    }

    public ReliableMessageException(String code, String message, Throwable cause,
                                    boolean retryable, Map<String, Object> context) {
        super(message, cause);
        this.code = code;
        this.retryable = retryable;
        this.context = context == null ? Collections.emptyMap() : Map.copyOf(context);
    }

    public String getCode() {
        return code;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public Map<String, Object> getContext() {
        return context;
    }
}
