package org.dw.netty.metrics;

import org.dw.netty.management.ConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

/**
 * 监控指标处理器
 * 
 * @author praying
 * @date 2024/3/18 21:04
 * @description MetricsHandler
 */
@Component
@ChannelHandler.Sharable
public class MetricsHandler extends ChannelDuplexHandler {
    private static final Logger log = LoggerFactory.getLogger(MetricsHandler.class);
    private final ConnectionManager connectionManager;
    private final Counter bytesRead;
    private final Counter bytesWritten;

    public MetricsHandler(MeterRegistry meterRegistry, ConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
        Gauge.builder("netty.connections.active", connectionManager, ConnectionManager::getActiveConnections)
                .description("The number of active Netty connections")
                .register(meterRegistry);

        this.bytesRead = Counter.builder("netty.bytes.read")
                .description("The total number of bytes read from Netty channels")
                .register(meterRegistry);

        this.bytesWritten = Counter.builder("netty.bytes.written")
                .description("The total number of bytes written to Netty channels")
                .register(meterRegistry);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        try {
            if (msg instanceof ByteBuf) {
                bytesRead.increment(((ByteBuf) msg).readableBytes());
            }
            super.channelRead(ctx, msg);
        } catch (Exception e) {
            log.error("监控指标收集异常 (channelRead): {}", e.getMessage(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        try {
            if (msg instanceof ByteBuf) {
                bytesWritten.increment(((ByteBuf) msg).readableBytes());
            }
            super.write(ctx, msg, promise);
        } catch (Exception e) {
            log.error("监控指标收集异常 (write): {}", e.getMessage(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("监控指标处理器异常: {}", cause.getMessage(), cause);
        // 将异常传播到 GlobalExceptionHandler 进行统一处理
        ctx.fireExceptionCaught(cause);
    }
} 