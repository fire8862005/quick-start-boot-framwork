package org.dw.netty.api.protocol;

import org.dw.netty.api.constant.ChannelAttributes;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议定义公开基类。
 * <p>
 * 固化公共 pipeline 顺序，业务侧只实现协议专属入站、出站和错误响应。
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
            context.addBusinessMessageDispatch(pipeline);
        }
        context.addGlobalExceptionHandler(pipeline);
    }

    protected void configureOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        context.addOutboundExceptionHandler(pipeline);
        addProtocolSpecificOutboundHandlers(pipeline, context);
        context.addOutboundInfrastructure(pipeline);
    }

    protected boolean usesBusinessMessageDispatch() {
        return metadata.businessMessageProtocol()
                && metadata.messageExchangePattern() == ProtocolMessageExchangePattern.BUSINESS_MESSAGE;
    }

    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected void addHandler(ChannelPipeline pipeline, EventExecutorGroup executorGroup, String name, ChannelHandler handler) {
        if (executorGroup == null) {
            addHandler(pipeline, name, handler);
            return;
        }
        pipeline.addLast(executorGroup, name, handler);
    }

    protected void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler) {
        pipeline.addLast(name, handler);
    }
}
