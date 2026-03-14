package org.dw.netty.core.handle.out;

import java.util.concurrent.TimeUnit;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import lombok.RequiredArgsConstructor;

/**
 * 出站写耗时指标处理器。
 * <p>
 * 在统一业务消息进入协议编码链前记录写起点，并在写完成时上报耗时。
 */
@Sharable
@RequiredArgsConstructor
public class OutboundWriteMetricsHandler extends ChannelOutboundHandlerAdapter {

    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof Message message)) {
            ctx.write(msg, promise);
            return;
        }

        long startNanos = System.nanoTime();
        String protocol = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        String messageType = resolveMessageType(message);
        promise.addListener(future -> nettyRuntimeMetricsRecorder.recordOutboundWriteDuration(
                protocol,
                messageType,
                System.nanoTime() - startNanos,
                TimeUnit.NANOSECONDS));
        ctx.write(message, promise);
    }

    private String resolveMessageType(Message message) {
        Class<? extends Message> messageType = message.getMessageType();
        return messageType == null ? message.getClass().getSimpleName() : messageType.getSimpleName();
    }
}
