package org.dw.netty.core.handle.in;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.message.MessageDispatchService;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Sharable
public class MessageDispatcherHandler extends SimpleChannelInboundHandler<Message> {

    private final MessageDispatchService messageDispatchService;

    public MessageDispatcherHandler(MessageDispatchService messageDispatchService) {
        this.messageDispatchService = messageDispatchService;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) {
        MdcUtils.withContext(ctx, () -> {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            Class<? extends Message> messageType = msg.getMessageType() == null ? msg.getClass() : msg.getMessageType();
            log.debug("[dispatcher] received message [connection={}, type={}, id={}, content={}]",
                    connectionId,
                    messageType.getSimpleName(),
                    msg.getId(),
                    msg.getContent());

            boolean handled = messageDispatchService.dispatch(ctx, msg);
            if (!handled) {
                log.warn("[dispatcher] no processor found for message type {}", messageType.getSimpleName());
            }
        });
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withContext(ctx, () -> log.error("[dispatcher] failed: {}", cause.getMessage(), cause));
        ctx.fireExceptionCaught(cause);
    }
}
