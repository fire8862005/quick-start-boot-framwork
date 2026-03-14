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
public class MessageDispatcherHandler extends SimpleChannelInboundHandler<Object> {

    private final MessageDispatchService messageDispatchService;
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public MessageDispatcherHandler(MessageDispatchService messageDispatchService) {
        this(messageDispatchService, null);
    }

    public MessageDispatcherHandler(MessageDispatchService messageDispatchService,
                                    NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.messageDispatchService = messageDispatchService;
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object inbound) {
        Message msg = unwrapMessage(inbound);
        if (msg == null) {
            ctx.fireChannelRead(inbound);
            return;
        }
        MdcUtils.withContext(ctx, () -> {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            Class<? extends Message> messageType = msg.getMessageType() == null ? msg.getClass() : msg.getMessageType();
            recordQueueDelay(ctx, inbound, messageType.getSimpleName());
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

    private Message unwrapMessage(Object inbound) {
        if (inbound instanceof DispatchEnvelope envelope) {
            return envelope.message();
        }
        if (inbound instanceof Message message) {
            return message;
        }
        return null;
    }

    private void recordQueueDelay(ChannelHandlerContext ctx, Object inbound, String messageType) {
        if (nettyRuntimeMetricsRecorder == null || !(inbound instanceof DispatchEnvelope envelope)) {
            return;
        }
        String protocol = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        nettyRuntimeMetricsRecorder.recordDispatchQueueDelay(
                protocol,
                messageType,
                System.nanoTime() - envelope.enqueueNanoTime(),
                java.util.concurrent.TimeUnit.NANOSECONDS);
    }
}
