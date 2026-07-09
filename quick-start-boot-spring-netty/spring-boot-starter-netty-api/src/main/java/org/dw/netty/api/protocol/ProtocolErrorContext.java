package org.dw.netty.api.protocol;

/**
 * 协议错误上下文。
 * <p>
 * 协议定义通过该上下文构造当前协议合法的错误响应。
 */
public record ProtocolErrorContext(
        String protocolName,
        String errorCode,
        String errorMessage,
        String exceptionId,
        String requestId,
        String requestType,
        Throwable cause) {
}
