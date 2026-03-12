package org.dw.netty.common.handle.in;

public record ProtocolErrorResponseContext(
        String protocolType,
        String errorCode,
        String errorMessage,
        String exceptionId,
        String requestId,
        String requestType) {
}
