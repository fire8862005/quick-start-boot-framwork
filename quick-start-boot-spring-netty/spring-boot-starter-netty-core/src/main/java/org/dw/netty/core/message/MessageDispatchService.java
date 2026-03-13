package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.constant.ChannelAttributes;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MessageDispatchService {

    private final MessageProcessorRegistry registry;
    private final InboundMessageInterceptionService inboundMessageInterceptionService;

    public MessageDispatchService(MessageProcessorRegistry registry) {
        this(registry, new InboundMessageInterceptionService(new InboundMessageInterceptorRegistry()));
    }

    public MessageDispatchService(MessageProcessorRegistry registry,
                                  InboundMessageInterceptionService inboundMessageInterceptionService) {
        this.registry = registry;
        this.inboundMessageInterceptionService = inboundMessageInterceptionService;
    }

    public boolean dispatch(ChannelHandlerContext ctx, Message message) {
        try {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(message.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(resolveMessageType(message).getSimpleName());

            Message interceptedMessage = inboundMessageInterceptionService.intercept(ctx, message);
            Class<? extends Message> messageType = resolveMessageType(interceptedMessage);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(interceptedMessage.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(messageType.getSimpleName());

            @SuppressWarnings("unchecked")
            MessageProcessor<Message> processor = (MessageProcessor<Message>) registry.getProcessor((Class<Message>) messageType);
            if (processor == null) {
                return false;
            }

            processor.handle(ctx, interceptedMessage);
            return true;
        } catch (Exception ex) {
            Class<? extends Message> messageType = resolveMessageType(message);
            log.error("Message dispatch failed for type {}: {}", messageType.getSimpleName(), ex.getMessage(), ex);
            ctx.fireExceptionCaught(ex);
            return true;
        } finally {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }

    private Class<? extends Message> resolveMessageType(Message message) {
        return message.getMessageType() == null ? message.getClass() : message.getMessageType();
    }
}
