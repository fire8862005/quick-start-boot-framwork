package org.dw.netty.common.handle.in;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

/**
 * 占位处理器
 * <p>
 * 用于在通道管道中作为占位符，标记业务处理线程池的位置。
 * 不执行任何实际操作，仅用于特定位置的标识。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
public class DummyChannelHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        // 直接传递给下一个处理器
        ctx.fireChannelRead(msg);
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        // 直接传递给下一个处理器
        ctx.fireExceptionCaught(cause);
    }
} 