package org.dw.netty.api.protocol;

import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

/**
 * 通用协议消息映射处理器。
 * <p>
 * 自定义协议可把原生入站对象交给该处理器转换为统一业务消息。
 */
public class ProtocolMessageMappingHandler extends SimpleChannelInboundHandler<Object> {

    private final String protocolName;
    private final String mapperKey;
    private final ProtocolMessageMapperRegistry protocolMessageMapperRegistry;

    public ProtocolMessageMappingHandler(String protocolName,
                                         String mapperKey,
                                         ProtocolMessageMapperRegistry protocolMessageMapperRegistry) {
        this.protocolName = protocolName;
        this.mapperKey = mapperKey;
        this.protocolMessageMapperRegistry = protocolMessageMapperRegistry;
    }

    public ProtocolMessageMappingHandler(String protocolName,
                                         String mapperKey,
                                         ProtocolRuntimeContext protocolRuntimeContext) {
        this(protocolName, mapperKey, protocolRuntimeContext.protocolMessageMapperRegistry());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object msg) {
        Message mapped = protocolMessageMapperRegistry.performExactlyOnce(protocolName, mapperKey, msg);
        ctx.fireChannelRead(mapped);
    }
}
