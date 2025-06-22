package org.dw.netty.handler;

import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.extern.slf4j.Slf4j;

/**
 * 心跳处理器
 * 
 * @author praying
 * @date 2024/3/17 22:50
 * @description HeartbeatHandler
 */
@Slf4j
@Component
@ChannelHandler.Sharable
public class HeartbeatHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        try {
            if (evt instanceof IdleStateEvent) {
                IdleStateEvent event = (IdleStateEvent) evt;
                if (event.state() == IdleState.READER_IDLE) {
                    log.info("Client read timeout, closing connection: {}", ctx.channel());
                    ctx.close();
                } else if (event.state() == IdleState.WRITER_IDLE) {
                    log.info("Client write timeout, closing connection: {}", ctx.channel());
                    ctx.close();
                } else if (event.state() == IdleState.ALL_IDLE) {
                    log.info("Client all timeout, closing connection: {}", ctx.channel());
                    ctx.close();
                }
            } else {
                super.userEventTriggered(ctx, evt);
            }
        } catch (Exception e) {
            log.error("心跳处理异常: {}", e.getMessage(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("心跳处理器异常: {}", cause.getMessage(), cause);
        // 将异常传播到 GlobalExceptionHandler 进行统一处理
        ctx.fireExceptionCaught(cause);
    }
} 