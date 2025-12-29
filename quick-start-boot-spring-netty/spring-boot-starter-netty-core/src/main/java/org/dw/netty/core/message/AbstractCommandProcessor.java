package org.dw.netty.core.message;


import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 消息处理器抽象基类，提供通用的消息处理逻辑
 * <p>
 * 此类实现了{@link CommandProcessor}接口，适用于处理不需要自动回复的消息。
 * 如果需要自动回复响应消息，请考虑使用{@link AbstractRequestProcessor}类。
 * <p>
 * 特性：
 * - 自动推断消息类型，无需手动实现getMessageType()
 * - 提供完整的消息处理生命周期钩子
 * - 内置异常处理，区分业务异常和系统异常
 * - 支持日志记录和监控
 * <p>
 * 使用此类时，只需实现doHandle()方法，即可完成核心业务逻辑。
 * 对于业务异常场景，可以抛出{@link BaseException}，系统会自动处理。
 * 
 * @author praying
 * @date 2024/3/18 22:35
 * @param <T> 消息类型
 */
@Slf4j
public abstract class AbstractCommandProcessor<T extends Message> implements CommandProcessor<T> {

    @Override
    public Class<T> getMessageType() {
        return ClassUtil.getActualType(this, AbstractCommandProcessor.class, "T");
    }

    @Override
    public void processCommand(ChannelHandlerContext ctx, T message) {
        // 设置当前消息信息，帮助异常处理器识别消息上下文
        try {
            // 只存储消息ID和类型，而不是整个消息对象
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(message.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(message.getMessageType().getSimpleName());
            
            log.debug("开始处理消息: {} - {}", message.getMessageType().getSimpleName(), message.getId());
            
            // 前置处理
            beforeHandle(ctx, message);
            
            // 核心业务处理
            doHandle(ctx, message);
            
            // 后置处理
            afterHandle(ctx, message);
            
            log.debug("消息处理完成: {} - {}", message.getMessageType().getSimpleName(), message.getId());
        } finally {
            // 清除当前消息属性 - 使用set(null)替代remove()
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
        // 不捕获异常，让异常自然传播到GlobalExceptionHandler
    }

    /**
     * 消息处理前的钩子方法
     * <p>
     * 在执行核心业务逻辑前调用，可用于准备资源、验证消息等
     * 
     * @param ctx 通道上下文
     * @param message 待处理的消息
     */
    protected void beforeHandle(ChannelHandlerContext ctx, T message) {
        // 子类可以重写此方法
    }
    
    /**
     * 核心业务处理方法，子类必须实现
     * <p>
     * 实现实际的业务逻辑。如果需要回复消息，可以使用ctx手动发送。
     * 
     * @param ctx 通道上下文
     * @param message 待处理的消息
     */
    protected abstract void doHandle(ChannelHandlerContext ctx, T message);
    
    /**
     * 消息处理后的钩子方法
     * <p>
     * 在核心业务逻辑执行后调用，可用于清理资源、发送通知等
     * 
     * @param ctx 通道上下文
     * @param message 已处理的消息
     */
    protected void afterHandle(ChannelHandlerContext ctx, T message) {
        // 子类可以重写此方法
    }
} 