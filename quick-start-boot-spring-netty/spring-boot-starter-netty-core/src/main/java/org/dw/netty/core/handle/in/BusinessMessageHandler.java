package org.dw.netty.core.handle.in;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@ChannelHandler.Sharable
public class BusinessMessageHandler extends SimpleChannelInboundHandler<Message> {

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) {
        // 此时 MDC 已有 connId + traceId
        log.debug("【业务处理】开始处理消息: {},类型{}", message.getId(), message.getMessageType());
        
        // 分发、处理、响应...
        // dispatchMessage(ctx, message);
    }
}