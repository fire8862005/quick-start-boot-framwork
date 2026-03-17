package org.dw.mqtt.exception;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MQTT 统一异常基类。
 * <p>
 * 所有 transport、协议编解码、拦截器和业务处理器抛出的异常最终都应尽量归并到这个模型，
 * 这样上层只需要围绕错误码、分类、是否可重试和上下文信息做处理。
 */
public class MqttException extends RuntimeException {

    /**
     * 面向调用方和监控系统的稳定错误码。
     */
    private final String errorCode;
    /**
     * 错误所属大类，便于按连接、发布、协议等维度聚合。
     */
    private final MqttExceptionCategory category;
    /**
     * 当前异常是否适合重试。
     */
    private final boolean retryable;
    /**
     * 与这次失败直接相关的上下文，例如 topic、clientId、protocolId。
     */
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
        // 复制为只读 Map，避免异常创建后还被外部继续篡改上下文。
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
