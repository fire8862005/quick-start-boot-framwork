package org.dw.netty.core.protocol;

import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundWriteMetricsHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

import io.netty.util.concurrent.EventExecutorGroup;

/**
 * 协议运行时上下文。
 * <p>
 * 统一收口协议定义在装配 pipeline 时可直接使用的框架基础能力，
 * 避免协议定义去 Spring 容器里自行查找一堆 Bean。
 */
public record ProtocolRuntimeContext(
        EventExecutorGroup businessGroup,
        MessageDispatchPreparationHandler messageDispatchPreparationHandler,
        MessageDispatcherHandler messageDispatcherHandler,
        GlobalExceptionHandler globalExceptionHandler,
        OutboundLoggingHandler outboundLoggingHandler,
        OutboundExceptionHandler outboundExceptionHandler,
        OutboundWriteMetricsHandler outboundWriteMetricsHandler,
        OutboundMessageInterceptorHandler outboundMessageInterceptorHandler,
        ProtocolMessageMapperRegistry protocolMessageMapperRegistry) {
}
