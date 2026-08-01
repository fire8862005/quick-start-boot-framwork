package org.dw.netty.api.processor;

import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 命令型消息处理器公开接口。
 *
 * @param <T> 需要处理的消息类型
 */
public interface CommandProcessor<T extends Message> extends MessageProcessor<T> {

    /**
     * 处理命令消息，不自动写回响应。
     */
    void processCommand(ChannelHandlerContext ctx, T command);

    @Override
    default void handle(ChannelHandlerContext ctx, T message) {
        processCommand(ctx, message);
    }

}
