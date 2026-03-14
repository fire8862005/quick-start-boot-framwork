package org.dw.netty.core.protocol;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.PipelineUtil;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议定义抽象基类。
 * <p>
 * 固化协议 metadata 和公共 handler 装配顺序；子类只需要关注协议特定的编解码链。
 */
@Slf4j
public abstract class AbstractProtocolDefinition implements ProtocolDefinition {

    private final ProtocolMetadata metadata;

    protected AbstractProtocolDefinition(String protocolName,
                                         ProtocolMessageExchangePattern messageExchangePattern,
                                         boolean businessMessageProtocol) {
        this.metadata = new ProtocolMetadata(protocolName, messageExchangePattern, businessMessageProtocol);
    }

    @Override
    public final ProtocolMetadata metadata() {
        return metadata;
    }

    @Override
    public final void configure(SocketChannel ch, ProtocolRuntimeContext context) {
        ChannelPipeline pipeline = ch.pipeline();
        ch.attr(ChannelAttributes.PROTOCOL_TYPE).set(metadata.protocolName());
        log.debug("Configuring {} pipeline", metadata.protocolName());
        configureInboundHandlers(pipeline, context);
        configureOutboundHandlers(pipeline, context);
        log.debug("Configured {} pipeline", metadata.protocolName());
    }

    protected void configureInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        addProtocolSpecificInboundHandlers(pipeline, context);
        if (usesBusinessMessageDispatch()) {
            addHandler(pipeline, "dispatchPreparationHandler", context.messageDispatchPreparationHandler());
            addHandler(pipeline, context.businessGroup(), "dispatcherHandler", context.messageDispatcherHandler());
        }
        addHandler(pipeline, "globalExceptionHandler", context.globalExceptionHandler());
    }

    protected void configureOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        addHandler(pipeline, "outboundExceptionHandler", context.outboundExceptionHandler());
        addProtocolSpecificOutboundHandlers(pipeline, context);
        addHandler(pipeline, "outboundLoggingHandler", context.outboundLoggingHandler());
        if (context.outboundWriteMetricsHandler() != null) {
            addHandler(pipeline, "outboundWriteMetricsHandler", context.outboundWriteMetricsHandler());
        }
        if (context.outboundMessageInterceptorHandler() != null) {
            addHandler(pipeline, "outboundMessageInterceptorHandler", context.outboundMessageInterceptorHandler());
        }
    }

    protected boolean usesBusinessMessageDispatch() {
        return metadata.businessMessageProtocol()
                && metadata.messageExchangePattern() == ProtocolMessageExchangePattern.BUSINESS_MESSAGE;
    }

    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected void addHandler(ChannelPipeline pipeline, EventExecutorGroup executorGroup, String name, ChannelHandler handler) {
        PipelineUtil.addHandler(pipeline, executorGroup, name, handler);
    }

    protected void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler) {
        PipelineUtil.addHandler(pipeline, name, handler);
    }
}
