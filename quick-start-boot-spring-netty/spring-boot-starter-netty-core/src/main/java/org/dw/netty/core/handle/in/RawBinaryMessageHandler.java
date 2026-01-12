package org.dw.netty.core.handle.in;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@ChannelHandler.Sharable
public class RawBinaryMessageHandler extends SimpleChannelInboundHandler<byte[]> {

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, byte[] payload) {
        if (payload.length == 8) {
            double value = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN).getDouble(0);
            log.info("收到原始数据: {}", value);
            // 转发给业务逻辑...
        }
    }
}