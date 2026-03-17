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
            // 非 Message 类型继续往后传，避免这个 handler 抢走不属于自己的入站对象。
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
            // businessGroup 前会先包一层 DispatchEnvelope，便于统计排队耗时。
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
        // 只有经过预处理包装的消息才具备入队时间戳，因此这里按 envelope 是否存在决定是否打点。
        String protocol = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        nettyRuntimeMetricsRecorder.recordDispatchQueueDelay(
                protocol,
                messageType,
                System.nanoTime() - envelope.enqueueNanoTime(),
                java.util.concurrent.TimeUnit.NANOSECONDS);
    }
}
