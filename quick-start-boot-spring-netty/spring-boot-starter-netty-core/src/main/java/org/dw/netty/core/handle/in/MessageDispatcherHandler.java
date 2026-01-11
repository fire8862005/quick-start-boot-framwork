package org.dw.netty.core.handle.in;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.message.MessageProcessorRegistryCenter;
import org.springframework.beans.factory.annotation.Autowired;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

/**
 * 消息分发处理器
 * <p>
 * 接收解码后的消息，并根据消息类型分发给相应的处理器。
 * 该处理器负责消息分发，但处理器的注册和管理由{@link MessageProcessorRegistryCenter}负责。
 * 这样实现了职责分离：Registry负责管理处理器，Handler负责分发消息。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class MessageDispatcherHandler extends SimpleChannelInboundHandler<Message> {

    /**
     * 消息处理器注册表，负责管理所有消息处理器
     */
    @Autowired
    private MessageProcessorRegistryCenter handlerRegistry;

    /**
     * 处理入站消息
     * <p>
     * 根据消息类型将消息分发给对应的处理器
     *
     * @param ctx 通道处理上下文
     * @param msg 消息对象
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        try {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            Class<?> messageType = msg.getMessageType();
            log.debug("【分发器】收到消息: [连接={}, 类型={}, 消息ID={}, 消息内容={}]",
                    connectionId, 
                    messageType.getSimpleName(), 
                    msg.getId()
                    ,msg.getContent());
            
            // 使用MessageHandlerRegistry处理消息分发
            boolean handled = handlerRegistry.handleMessage(ctx, msg);
            
            if (!handled) {
                log.warn("【分发器】未找到消息类型 {} 的处理器", messageType.getSimpleName());
                // 如果没有找到处理器，可以选择继续传递消息或者丢弃
                // ctx.fireChannelRead(msg);
            }
        } catch (Exception e) {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            log.error("【分发器】消息分发处理器异常: [连接={}], 异常: {}",
                    connectionId, e.getMessage(), e);
            ctx.fireExceptionCaught(e);
        }
    }
} 