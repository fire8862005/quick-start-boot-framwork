package org.dw.mqtt.common.exception;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MQTT 统一异常基类。
 * <p>
 * common 模块只保留协议无关的错误码、分类、重试语义和上下文，避免 v3/v5
 * 任一侧的 envelope 或第三方客户端类型泄露到公共底座。
 */
public class MqttException extends RuntimeException {

    private final String errorCode;
    private final MqttExceptionCategory category;
    private final boolean retryable;
    private final Map<String, Object> context;

    public MqttException(String errorCode,
                         MqttExceptionCategory category,
                         boolean retryable,
                         String message,
                         Throwable cause,
                         Map<String, Object> context) {
        super(message, cause);
        this.errorCode = errorCode;
        this.category = category;
        this.retryable = retryable;
        this.context = context == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(context));
    }

    public String getErrorCode() {
        return errorCode;
    }

    public MqttExceptionCategory getCategory() {
        return category;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public Map<String, Object> getContext() {
        return context;
    }
}
