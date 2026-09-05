package org.dw.netty.core.message;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.processor.MessageProcessor;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MessageDispatchService {

    private final MessageProcessorRegistry registry;

    private final InboundMessageInterceptionService inboundMessageInterceptionService;

    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public MessageDispatchService(MessageProcessorRegistry registry) {
        this(registry, new InboundMessageInterceptionService(new InboundMessageInterceptorRegistry()), null);
    }

    public MessageDispatchService(MessageProcessorRegistry registry,
            InboundMessageInterceptionService inboundMessageInterceptionService) {
        this(registry, inboundMessageInterceptionService, null);
    }

    public MessageDispatchService(MessageProcessorRegistry registry,
            InboundMessageInterceptionService inboundMessageInterceptionService,
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.registry = registry;
        this.inboundMessageInterceptionService = inboundMessageInterceptionService;
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
    }

    public boolean dispatch(ChannelHandlerContext ctx, Message message) {
        try {
            // 当前消息的 ID / 类型先挂到 channel attr，方便异常处理和日志统一取值。
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(message.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(resolveMessageType(message).getSimpleName());

            // 所有入站拦截器先执行，业务处理器永远只看到“拦截后的最终消息”。
            NettyMessageContext messageContext = new NettyMessageContext(ctx);
            Message interceptedMessage = inboundMessageInterceptionService.intercept(ctx, messageContext, message);
            Class<? extends Message> messageType = resolveMessageType(interceptedMessage);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(interceptedMessage.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(messageType.getSimpleName());

            @SuppressWarnings("unchecked")
            MessageProcessor<Message> processor = (MessageProcessor<Message>) registry
                .getProcessor((Class<Message>) messageType);
            if (processor == null) {
                // 未找到处理器时返回 false，让上游决定是否继续告警，而不是直接吞掉。
                return false;
            }

            long startNanos = System.nanoTime();
            processor.handle(messageContext, interceptedMessage);
            recordDispatchHandleDuration(ctx, messageType.getSimpleName(), startNanos);
            return true;
        }
        catch (Exception ex) {
            Class<? extends Message> messageType = resolveMessageType(message);
            recordDispatchError(ctx, messageType.getSimpleName());
            log.error("Message dispatch failed for type {}: {}", messageType.getSimpleName(), ex.getMessage(), ex);
            ctx.fireExceptionCaught(ex);
            return true;
        }
        finally {
            // attr 只代表“当前正在处理的消息”，处理结束后必须及时清空，避免污染下一条消息。
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }

    private Class<? extends Message> resolveMessageType(Message message) {
        return message.getMessageType() == null ? message.getClass() : message.getMessageType();
    }

    private void recordDispatchHandleDuration(ChannelHandlerContext ctx, String messageType, long startNanos) {
        if (nettyRuntimeMetricsRecorder == null) {
            return;
        }
        String protocol = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        nettyRuntimeMetricsRecorder.recordDispatchHandleDuration(protocol, messageType, System.nanoTime() - startNanos,
                java.util.concurrent.TimeUnit.NANOSECONDS);
    }

    private void recordDispatchError(ChannelHandlerContext ctx, String messageType) {
        if (nettyRuntimeMetricsRecorder == null) {
            return;
        }
        String protocol = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        nettyRuntimeMetricsRecorder.recordDispatchError(protocol, messageType);
    }

}
