package org.dw.netty.core.handle.in;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

/**
 * 分发前置包装处理器。
 * <p>
 * 在统一业务消息进入 `businessGroup` 前记录入队时间，用于统计排队等待耗时。
 */
@Sharable
public class MessageDispatchPreparationHandler extends SimpleChannelInboundHandler<Message> {

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) {
        ctx.fireChannelRead(new DispatchEnvelope(msg, System.nanoTime()));
    }
}
