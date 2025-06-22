package org.dw.netty.internal;

import org.dw.netty.handler.MessageHandlerRegistry;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 内部消息分发器，负责将消息路由到对应的处理器
 * 此类不对外暴露，仅供框架内部使用
 * 
 * @author praying
 * @date 2024/3/18 22:55
 * @description InternalMessageDispatcherHandler
 */
@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class InternalMessageDispatcherHandler extends SimpleChannelInboundHandler<Message> {

    private final MessageHandlerRegistry messageHandlerRegistry;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) {
        if (message == null) {
            log.warn("收到空消息，忽略处理");
            return;
        }

        try {
            log.debug("分发消息: {} - {}", message.getMessageType(), message.getMessageId());
            // 直接使用注册中心的方法处理消息，避免类型转换问题
            messageHandlerRegistry.handleMessage(message);
        } catch (Exception e) {
            log.error("消息处理异常: {} - {}", message.getMessageType(), message.getMessageId(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("消息分发器异常: {}", cause.getMessage(), cause);
        // 将异常传播到 GlobalExceptionHandler 进行统一处理
        ctx.fireExceptionCaught(cause);
    }
} 