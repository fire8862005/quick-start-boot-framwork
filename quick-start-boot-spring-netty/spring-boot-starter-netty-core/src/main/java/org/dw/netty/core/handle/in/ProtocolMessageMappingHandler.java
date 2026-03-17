package org.dw.netty.core.handle.in;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 通用协议消息映射处理器。
 * <p>
 * 用于把协议原生入站对象按“协议名 + mapperKey”委托给统一映射注册表，转换为业务 {@link Message}。
 */
@RequiredArgsConstructor
@Slf4j
public class ProtocolMessageMappingHandler extends SimpleChannelInboundHandler<Object> {

    private final String protocolName;
    private final String mapperKey;
    private final ProtocolMessageMapperRegistry protocolMessageMapperRegistry;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object inbound) {
        if (inbound == null) {
            throw new IllegalArgumentException("Inbound payload cannot be null");
        }
        // 当前 handler 只负责“按协议 + mapperKey 找映射器”，不掺杂任何业务逻辑。
        Message message = protocolMessageMapperRegistry.performExactlyOnce(protocolName, mapperKey, inbound);
        ctx.fireChannelRead(message);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withContext(ctx, () -> {
            log.error("【连接异常】协议消息映射处理器异常: protocol={}, mapperKey={}, message={}",
                    protocolName, mapperKey, cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
}
