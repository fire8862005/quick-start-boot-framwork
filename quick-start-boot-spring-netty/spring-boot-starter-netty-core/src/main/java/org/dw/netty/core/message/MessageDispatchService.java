package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MessageDispatchService {

    private final MessageProcessorRegistry registry;

    public MessageDispatchService(MessageProcessorRegistry registry) {
        this.registry = registry;
    }

    public boolean dispatch(ChannelHandlerContext ctx, Message message) {
        Class<? extends Message> messageType = message.getMessageType() == null ? message.getClass() : message.getMessageType();
        @SuppressWarnings("unchecked")
        MessageProcessor<Message> processor = (MessageProcessor<Message>) registry.getProcessor((Class<Message>) messageType);
        if (processor == null) {
            return false;
        }
        try {
            processor.handle(ctx, message);
            return true;
        } catch (Exception ex) {
            log.error("Message dispatch failed for type {}: {}", messageType.getSimpleName(), ex.getMessage(), ex);
            ctx.fireExceptionCaught(ex);
            return true;
        }
    }
}
