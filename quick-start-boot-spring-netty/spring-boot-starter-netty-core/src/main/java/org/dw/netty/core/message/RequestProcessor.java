package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 请求-响应模式的处理器接口
 * <p>
 * 用于处理需要回复的消息。处理器会接收并处理请求消息，然后返回响应消息，
 * 框架会自动将响应消息发送回客户端。
 * <p>
 * 适用于如下场景：
 * - 客户端-服务器交互请求
 * - 需要确认接收的消息
 * - RPC或类RPC调用
 * <p>
 * 如果不需要自动回复，请使用 {@link CommandProcessor} 接口。
 *
 * @param <T_REQ> 请求消息的类型
 * @param <R_RES> 响应消息的类型
 * @author praying
 * @date 2024/03/20
 */
public interface RequestProcessor<T_REQ extends Message, R_RES extends Message> extends MessageProcessor<T_REQ> {

    /**
     * 处理请求消息并返回一个响应
     * <p>
     * 实现此方法处理请求消息并生成响应。
     * 返回的响应消息将被自动发送回客户端。
     *
     * @param ctx     上下文环境，提供通道信息和连接状态
     * @param request 收到的请求消息
     * @return 响应消息，将自动发送回客户端；如果返回null则不发送响应
     */
    R_RES processRequest(ChannelHandlerContext ctx, T_REQ request);

    /**
     * 这是一个适配器方法，用于在 MessageDispatcherHandler 中统一处理。
     * 它不应该被直接调用或重写。
     *
     * @param ctx     ChannelHandlerContext，由框架提供
     * @param message 消息对象
     */
    @Override
    default void handle(ChannelHandlerContext ctx, T_REQ message) {
        R_RES response = processRequest(ctx, message);
        if (response != null) {
            ctx.channel().writeAndFlush(response);
        }
    }
} 