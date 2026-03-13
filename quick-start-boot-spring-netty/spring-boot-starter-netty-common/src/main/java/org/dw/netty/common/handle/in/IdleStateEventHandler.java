package org.dw.netty.common.handle.in;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.HeartbeatMessage;
import org.dw.netty.common.support.HeartbeatUtils;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.common.support.NettyProperties;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.extern.slf4j.Slf4j;

/**
 * 空闲状态事件处理器
 * <p>
 * 处理由IdleStateHandler触发的空闲状态事件。
 * 可以根据读空闲、写空闲或全空闲事件执行不同操作，
 * 如发送心跳、关闭无活动连接等。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class IdleStateEventHandler extends ChannelInboundHandlerAdapter {

    /**
     * 每个通道的空闲计数器，用于跟踪连续空闲事件
     */
    private final ConcurrentHashMap<Channel, AtomicInteger> idleCounters = new ConcurrentHashMap<>();
    
    /**
     * 空闲时间配置
     */
    private final NettyProperties.IdleTimeProperties idleTimeProperties;

    /**
     * 构造函数
     *
     * @param nettyProperties Netty配置参数
     */
    public IdleStateEventHandler(NettyProperties nettyProperties) {
        this.idleTimeProperties = nettyProperties.getIdleTime();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof ByteBuf buf) {
            if (HeartbeatUtils.isPing(buf)) {
                log.debug("收到客户端 PING，回复 PONG");
                ctx.writeAndFlush(Unpooled.wrappedBuffer(HeartbeatMessage.PONG));
                buf.release();
                // 心跳包不传递给后续 handler
                return;
            } else if (HeartbeatUtils.isPong(buf)) {
                log.debug("收到客户端 PONG，连接活跃");
                buf.release();
                return;
            }
        }
        // 非心跳包，继续传递给后续处理链
        ctx.fireChannelRead(msg);
    }

    /**
     * 处理 Netty 用户事件
     * <p>
     * 特别处理 IdleStateEvent，处理连接的空闲状态
     *
     * @param ctx 通道处理上下文
     * @param evt Netty 用户事件对象
     */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
        if (evt instanceof IdleStateEvent idleEvent) {
            MdcUtils.withConnectionContext(ctx, () -> {
                String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();

                // 获取当前通道的空闲计数器
                AtomicInteger counter = idleCounters.computeIfAbsent(ctx.channel(), ch -> new AtomicInteger(0));
                int count = counter.incrementAndGet();

                // 根据空闲类型进行处理
                if (idleEvent.state() == IdleState.READER_IDLE) {
                    handleReaderIdle(ctx, connectionId, count);
                } else if (idleEvent.state() == IdleState.WRITER_IDLE) {
                    handleWriterIdle(ctx, connectionId, count);
                } else if (idleEvent.state() == IdleState.ALL_IDLE) {
                    handleAllIdle(ctx, connectionId, count);
                }
            });

        } else {
            // 传递其他类型的事件
            ctx.fireUserEventTriggered(evt);
        }
    }
    
    /**
     * 处理读空闲事件
     *
     * @param ctx 通道处理上下文
     * @param connectionId 连接ID
     * @param count 连续空闲次数
     */
    private void handleReaderIdle(ChannelHandlerContext ctx, String connectionId, int count) {
        log.debug("检测到读空闲: [连接={}, 次数={}, 超时={}s]", 
                connectionId, count, idleTimeProperties.getReader());
        
        // 如果超过最大空闲次数，关闭连接
        if (count > idleTimeProperties.getMaxIdleCount()) {
            log.warn("读空闲超过最大次数: [连接={}, 次数={}]，关闭连接", connectionId, count);
            ctx.close();
        }
    }
    
    /**
     * 处理写空闲事件
     *
     * @param ctx 通道处理上下文
     * @param connectionId 连接ID
     * @param count 连续空闲次数
     */
    private void handleWriterIdle(ChannelHandlerContext ctx, String connectionId, int count) {
        log.debug("检测到写空闲: [连接={}, 次数={}, 超时={}s]", 
                connectionId, count, idleTimeProperties.getWriter());

        // 可选：服务端主动发 PING 探活
        log.debug("服务端主动发送 PING 探活");
        ctx.writeAndFlush(Unpooled.wrappedBuffer(HeartbeatMessage.PING));
    }
    
    /**
     * 处理全空闲事件
     *
     * @param ctx 通道处理上下文
     * @param connectionId 连接ID
     * @param count 连续空闲次数
     */
    private void handleAllIdle(ChannelHandlerContext ctx, String connectionId, int count) {
        log.debug("检测到全空闲: [连接={}, 次数={}, 超时={}s]", 
                connectionId, count, idleTimeProperties.getAll());
        
        // 如果超过最大空闲次数，关闭连接
        if (count > idleTimeProperties.getMaxIdleCount()) {
            log.warn("全空闲超过最大次数: [连接={}, 次数={}]，关闭连接", connectionId, count);
            ctx.close();
        }
    }
    
    /**
     * 通道关闭时调用
     * <p>
     * 清理资源
     *
     * @param ctx 通道处理上下文
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        // 移除计数器，避免内存泄漏
        idleCounters.remove(ctx.channel());
        ctx.fireChannelInactive();
    }
    
    /**
     * 异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【连接异常】: 空闲状态处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
} 
