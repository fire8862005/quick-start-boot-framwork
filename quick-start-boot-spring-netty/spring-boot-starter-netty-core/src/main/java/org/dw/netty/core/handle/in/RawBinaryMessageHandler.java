package org.dw.netty.core.handle.in;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.dw.netty.common.support.MdcUtils;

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

    /**
     * 异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withContext(ctx, () -> {
            log.error("【连接异常】: RawBinary消息处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
}