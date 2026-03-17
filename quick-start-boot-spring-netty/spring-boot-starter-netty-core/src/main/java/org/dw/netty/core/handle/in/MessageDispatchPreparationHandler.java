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
        // 这里只做轻量包装，不做任何业务判断，目的是把“进入业务线程池前”的时间点固定下来。
        ctx.fireChannelRead(new DispatchEnvelope(msg, System.nanoTime()));
    }
}
