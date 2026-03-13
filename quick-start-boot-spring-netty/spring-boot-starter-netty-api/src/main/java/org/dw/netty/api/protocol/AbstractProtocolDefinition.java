package org.dw.netty.api.protocol;

import io.netty.channel.ChannelPipeline;

/**
 * 自定义协议定义公开基类。
 * <p>
 * 业务侧若需新增协议，推荐继承该基类；若需覆盖框架默认协议，则应继承对应默认协议覆盖基类。
 */
public abstract class AbstractProtocolDefinition extends org.dw.netty.core.protocol.AbstractProtocolDefinition
        implements ProtocolDefinition {

    protected AbstractProtocolDefinition(String protocolName,
                                         ProtocolMessageExchangePattern messageExchangePattern,
                                         boolean businessMessageProtocol) {
        super(protocolName,
                org.dw.netty.core.protocol.ProtocolMessageExchangePattern.valueOf(messageExchangePattern.name()),
                businessMessageProtocol);
    }

    @Override
    protected final void addProtocolSpecificInboundHandlers(
            ChannelPipeline pipeline,
            org.dw.netty.core.protocol.ProtocolRuntimeContext context) {
        addProtocolSpecificInboundHandlers(pipeline, new ProtocolRuntimeContext(context));
    }

    @Override
    protected final void addProtocolSpecificOutboundHandlers(
            ChannelPipeline pipeline,
            org.dw.netty.core.protocol.ProtocolRuntimeContext context) {
        addProtocolSpecificOutboundHandlers(pipeline, new ProtocolRuntimeContext(context));
    }

    @Override
    public final Object buildErrorResponse(org.dw.netty.core.protocol.ProtocolErrorContext context) {
        return buildErrorResponse(new ProtocolErrorContext(context));
    }

    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context);

    protected abstract Object buildErrorResponse(ProtocolErrorContext context);
}
