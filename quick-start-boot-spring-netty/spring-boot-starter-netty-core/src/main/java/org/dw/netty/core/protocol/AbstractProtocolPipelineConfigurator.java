package org.dw.netty.core.protocol;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.support.PipelineUtil;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractProtocolPipelineConfigurator implements ProtocolPipelineConfigurator {

    protected final MessageDispatcherHandler dispatcherHandler;
    protected final EventExecutorGroup businessGroup;
    protected final GlobalExceptionHandler globalExceptionHandler;
    protected final OutboundLoggingHandler outboundLoggingHandler;
    protected final OutboundExceptionHandler outboundExceptionHandler;
    protected final OutboundMessageInterceptorHandler outboundMessageInterceptorHandler;

    protected AbstractProtocolPipelineConfigurator(
            MessageDispatcherHandler dispatcherHandler,
            EventExecutorGroup businessGroup,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundExceptionHandler outboundExceptionHandler,
            OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
        this.dispatcherHandler = dispatcherHandler;
        this.businessGroup = businessGroup;
        this.globalExceptionHandler = globalExceptionHandler;
        this.outboundLoggingHandler = outboundLoggingHandler;
        this.outboundExceptionHandler = outboundExceptionHandler;
        this.outboundMessageInterceptorHandler = outboundMessageInterceptorHandler;
    }

    @Override
    public void configure(SocketChannel ch) {
        ChannelPipeline pipeline = ch.pipeline();
        String protocolName = getProtocolName();
        ch.attr(ChannelAttributes.PROTOCOL_TYPE).set(protocolName);
        log.debug("Configuring {} pipeline", protocolName);
        configureInboundHandlers(pipeline);
        configureOutboundHandlers(pipeline);
        log.debug("Configured {} pipeline", protocolName);
    }

    protected void configureInboundHandlers(ChannelPipeline pipeline) {
        addProtocolSpecificInboundHandlers(pipeline);
        if (usesBusinessMessageDispatch()) {
            addHandler(pipeline, businessGroup, "dispatcherHandler", dispatcherHandler);
        }
        addHandler(pipeline, "globalExceptionHandler", globalExceptionHandler);
    }

    protected void configureOutboundHandlers(ChannelPipeline pipeline) {
        addHandler(pipeline, "outboundExceptionHandler", outboundExceptionHandler);
        addHandler(pipeline, "outboundLoggingHandler", outboundLoggingHandler);
        addProtocolSpecificOutboundHandlers(pipeline);
        if (outboundMessageInterceptorHandler != null) {
            addHandler(pipeline, "outboundMessageInterceptorHandler", outboundMessageInterceptorHandler);
        }
    }

    protected boolean usesBusinessMessageDispatch() {
        return getMessageExchangePattern() == ProtocolMessageExchangePattern.BUSINESS_MESSAGE;
    }

    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline);

    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline);

    protected void addHandler(ChannelPipeline pipeline, EventExecutorGroup executorGroup, String name, ChannelHandler handler) {
        PipelineUtil.addHandler(pipeline, executorGroup, name, handler);
    }

    protected void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler) {
        PipelineUtil.addHandler(pipeline, name, handler);
    }
}
