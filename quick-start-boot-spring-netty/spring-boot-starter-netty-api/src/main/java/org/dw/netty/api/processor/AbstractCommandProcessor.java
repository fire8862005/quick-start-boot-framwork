package org.dw.netty.api.processor;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 命令型消息处理器公开基类。
 * <p>
 * 统一维护当前消息上下文属性，异常交给框架全局异常处理器处理。
 */
@Slf4j
public abstract class AbstractCommandProcessor<T extends Message> implements CommandProcessor<T> {

    @Override
    public Class<T> getMessageType() {
        return ClassUtil.getActualType(this, AbstractCommandProcessor.class, "T");
    }

    @Override
    public void processCommand(ChannelHandlerContext ctx, T message) {
        try {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(message.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(message.getMessageType().getSimpleName());
            log.debug("开始处理消息: {} - {}", message.getMessageType().getSimpleName(), message.getId());
            beforeHandle(ctx, message);
            doHandle(ctx, message);
            afterHandle(ctx, message);
            log.debug("消息处理完成: {} - {}", message.getMessageType().getSimpleName(), message.getId());
        }
        finally {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }

    protected void beforeHandle(ChannelHandlerContext ctx, T message) {
    }

    protected abstract void doHandle(ChannelHandlerContext ctx, T message);

    protected void afterHandle(ChannelHandlerContext ctx, T message) {
    }

}
