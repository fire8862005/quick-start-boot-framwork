package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 命令模式的处理器接口
 * <p>
 * 用于处理不需要回复的消息。处理器会接收并处理消息，但不会自动发送响应。
 * 适用于如下场景：
 * - 单向通知消息
 * - 广播或发布消息
 * - 只需执行操作但不需要响应的指令
 * <p>
 * 如果需要处理并回复消息，请使用 {@link RequestProcessor} 接口。
 *
 * @param <T> 需要处理的消息类型
 * @author praying
 * @date 2024/3/17 21:23
 */
public interface CommandProcessor<T extends Message> extends MessageProcessor<T> {

    /**
     * 处理一个命令消息
     * <p>
     * 实现此方法处理命令消息。处理完成后不会自动发送响应。
     * 如果需要发送响应，可以使用提供的ChannelHandlerContext手动发送。
     *
     * @param ctx     ChannelHandlerContext，用于执行通道操作，如有需要可以手动发送响应
     * @param command 收到的命令消息
     */
    void processCommand(ChannelHandlerContext ctx, T command);

    /**
     * 这是一个适配器方法，用于在 MessageDispatcherHandler 中统一处理。
     * 它不应该被直接调用或重写。
     *
     * @param ctx     ChannelHandlerContext，由框架提供
     * @param message 消息对象
     */
    @Override
    default void handle(ChannelHandlerContext ctx, T message) {
        this.processCommand(ctx, message);
    }
} 