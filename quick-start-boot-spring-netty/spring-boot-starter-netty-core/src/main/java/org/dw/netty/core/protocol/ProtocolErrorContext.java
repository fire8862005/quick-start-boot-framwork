package org.dw.netty.core.protocol;

/**
 * 协议错误上下文。
 * <p>
 * 统一承载协议定义构造错误响应时所需的上下文信息。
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
