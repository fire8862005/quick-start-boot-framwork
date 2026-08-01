package org.dw.netty.api.processor;

import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 请求/响应型消息处理器公开接口。
 *
 * @param <T_REQ> 请求消息类型
 * @param <R_RES> 响应消息类型
 */
public interface RequestProcessor<T_REQ extends Message, R_RES extends Message> extends MessageProcessor<T_REQ> {

    /**
     * 处理请求并返回响应；返回 {@code null} 时不自动写回。
     */
    R_RES processRequest(ChannelHandlerContext ctx, T_REQ request);

    @Override
    default void handle(ChannelHandlerContext ctx, T_REQ message) {
        R_RES response = processRequest(ctx, message);
        if (response != null) {
            ctx.channel().writeAndFlush(response);
        }
    }

}
