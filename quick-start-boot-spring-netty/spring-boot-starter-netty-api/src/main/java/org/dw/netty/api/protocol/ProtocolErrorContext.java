package org.dw.netty.api.protocol;

/**
 * 协议错误上下文公开包装。
 * <p>
 * 用于自定义协议定义在构造错误响应时读取统一错误上下文。
 */
public final class ProtocolErrorContext {

    private final org.dw.netty.core.protocol.ProtocolErrorContext delegate;

    public ProtocolErrorContext(org.dw.netty.core.protocol.ProtocolErrorContext delegate) {
        this.delegate = delegate;
    }

    public String protocolName() {
        return delegate.protocolName();
    }

    public String errorCode() {
        return delegate.errorCode();
    }

    public String errorMessage() {
        return delegate.errorMessage();
    }

    public String exceptionId() {
        return delegate.exceptionId();
    }

    public String requestId() {
        return delegate.requestId();
    }

    public String requestType() {
        return delegate.requestType();
    }

    public Throwable cause() {
        return delegate.cause();
    }

    org.dw.netty.core.protocol.ProtocolErrorContext unwrap() {
        return delegate;
    }
}
