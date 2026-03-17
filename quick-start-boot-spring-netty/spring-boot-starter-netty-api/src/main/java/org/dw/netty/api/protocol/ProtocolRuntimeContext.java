package org.dw.netty.api.protocol;

import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

import io.netty.util.concurrent.EventExecutorGroup;

/**
 * 协议运行时上下文公开包装。
 * <p>
 * 自定义协议定义可通过该包装读取框架提供的运行时基础能力，
 * 同时避免直接暴露 core 层实现类给业务侧。
 */
public final class ProtocolRuntimeContext {

    private final org.dw.netty.core.protocol.ProtocolRuntimeContext delegate;

    public ProtocolRuntimeContext(org.dw.netty.core.protocol.ProtocolRuntimeContext delegate) {
        this.delegate = delegate;
    }

    public EventExecutorGroup businessGroup() {
        return delegate.businessGroup();
    }

    public org.dw.netty.core.handle.in.MessageDispatchPreparationHandler messageDispatchPreparationHandler() {
        return delegate.messageDispatchPreparationHandler();
    }

    public MessageDispatcherHandler messageDispatcherHandler() {
        return delegate.messageDispatcherHandler();
    }

    public org.dw.netty.core.handle.in.GlobalExceptionHandler globalExceptionHandler() {
        return delegate.globalExceptionHandler();
    }

    public org.dw.netty.common.handle.out.OutboundLoggingHandler outboundLoggingHandler() {
        return delegate.outboundLoggingHandler();
    }

    public org.dw.netty.common.handle.out.OutboundExceptionHandler outboundExceptionHandler() {
        return delegate.outboundExceptionHandler();
    }

    public org.dw.netty.core.handle.out.OutboundWriteMetricsHandler outboundWriteMetricsHandler() {
        return delegate.outboundWriteMetricsHandler();
    }

    public OutboundMessageInterceptorHandler outboundMessageInterceptorHandler() {
        return delegate.outboundMessageInterceptorHandler();
    }

    public ProtocolMessageMapperRegistry protocolMessageMapperRegistry() {
        return delegate.protocolMessageMapperRegistry();
    }

    /**
     * 仅供 API 适配层内部把公开包装还原回 core 上下文时使用。
     */
    org.dw.netty.core.protocol.ProtocolRuntimeContext unwrap() {
        return delegate;
    }
}
