package org.dw.netty.core.protocol;

import org.dw.netty.core.protocol.support.ProtocolMessageMapperResolver;
import org.dw.netty.core.handle.in.ProtocolMessageMappingHandler;
import org.dw.netty.common.support.PipelineUtil;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundWriteMetricsHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;

import io.netty.channel.ChannelPipeline;
import io.netty.util.concurrent.EventExecutorGroup;

/**
 * 协议运行时上下文。
 * <p>
 * 统一收口协议定义在装配 pipeline 时可直接使用的框架基础能力， 避免协议定义去 Spring 容器里自行查找一堆 Bean。
 */
public record ProtocolRuntimeContext(EventExecutorGroup businessGroup,
        MessageDispatchPreparationHandler messageDispatchPreparationHandler,
        MessageDispatcherHandler messageDispatcherHandler, GlobalExceptionHandler globalExceptionHandler,
        OutboundLoggingHandler outboundLoggingHandler, OutboundExceptionHandler outboundExceptionHandler,
        OutboundWriteMetricsHandler outboundWriteMetricsHandler,
        OutboundMessageInterceptorHandler outboundMessageInterceptorHandler,
        ProtocolMessageMapperResolver protocolMessageMapperResolver)
        implements
            org.dw.netty.api.protocol.ProtocolRuntimeContext {

    @Override
    public void addBusinessMessageDispatch(ChannelPipeline pipeline) {
        // 统一业务消息先做分发准备，再切换到业务线程池执行处理器。
        PipelineUtil.addHandler(pipeline, "dispatchPreparationHandler", messageDispatchPreparationHandler);
        PipelineUtil.addHandler(pipeline, businessGroup, "dispatcherHandler", messageDispatcherHandler);
    }

    @Override
    public void addGlobalExceptionHandler(ChannelPipeline pipeline) {
        PipelineUtil.addHandler(pipeline, "globalExceptionHandler", globalExceptionHandler);
    }

    @Override
    public void addOutboundExceptionHandler(ChannelPipeline pipeline) {
        PipelineUtil.addHandler(pipeline, "outboundExceptionHandler", outboundExceptionHandler);
    }

    @Override
    public void addOutboundInfrastructure(ChannelPipeline pipeline) {
        PipelineUtil.addHandler(pipeline, "outboundLoggingHandler", outboundLoggingHandler);
        if (outboundWriteMetricsHandler != null) {
            PipelineUtil.addHandler(pipeline, "outboundWriteMetricsHandler", outboundWriteMetricsHandler);
        }
        if (outboundMessageInterceptorHandler != null) {
            PipelineUtil.addHandler(pipeline, "outboundMessageInterceptorHandler", outboundMessageInterceptorHandler);
        }
    }

    @Override
    public void addMessageMapping(ChannelPipeline pipeline, String handlerName, String mapperKey) {
        PipelineUtil.addHandler(pipeline, handlerName,
                new ProtocolMessageMappingHandler(mapperKey, protocolMessageMapperResolver));
    }
}
