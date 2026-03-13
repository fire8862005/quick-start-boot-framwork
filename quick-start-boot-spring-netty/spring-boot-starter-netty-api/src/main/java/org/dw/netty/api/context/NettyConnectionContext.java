package org.dw.netty.api.context;

import org.dw.netty.common.constant.ChannelAttributes;

import io.netty.channel.ChannelHandlerContext;

/**
 * 连接上下文公开助手。
 * <p>
 * 业务处理器若需要读取当前连接ID，推荐通过该助手访问，而不是直接依赖内部属性常量。
 */
public final class NettyConnectionContext {

    private NettyConnectionContext() {
    }

    /**
     * 返回当前连接ID；若当前通道尚未绑定连接ID则返回 {@code null}。
     */
    public static String currentConnectionId(ChannelHandlerContext ctx) {
        if (ctx == null) {
            return null;
        }
        return ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
    }
}
