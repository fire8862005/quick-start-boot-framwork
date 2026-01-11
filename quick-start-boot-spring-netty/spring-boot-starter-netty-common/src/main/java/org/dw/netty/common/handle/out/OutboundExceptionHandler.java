package org.dw.netty.common.handle.out;

import org.dw.netty.common.constant.ChannelAttributes;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * 出站异常处理器
 * <p>
 * 专门处理出站消息过程中发生的异常，提供统一的异常处理逻辑。
 * 这可以防止未处理的异常导致连接关闭或其他意外行为。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class OutboundExceptionHandler extends ChannelOutboundHandlerAdapter {

    /**
     * 处理写操作失败
     * <p>
     * 当写操作失败时调用，详细记录失败原因
     *
     * @param ctx 通道处理上下文
     * @param msg 出站消息对象
     * @param promise promise
     */
    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        try {
            // 添加写操作结果监听器
            promise.addListener(future -> {
                if (!future.isSuccess()) {
                    String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
                    
                    log.error("消息写入失败: [连接={}, 类型={}], 异常: {}", 
                            connectionId, 
                            msg.getClass().getSimpleName(), 
                            future.cause() != null ? future.cause().getMessage() : "未知原因", 
                            future.cause());
                }
            });
            
            // 继续处理
            ctx.write(msg, promise);
        } catch (Exception e) {
            // 获取连接ID
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            
            // 记录详细的异常信息
            log.error("出站操作异常: [连接={}, 地址={}], 异常: {}", 
                    connectionId, 
                    ctx.channel().remoteAddress(), 
                    e.getMessage(), 
                    e);
            
            // 将异常传递给下一个处理器
            ctx.fireExceptionCaught(e);
        }
    }
} 