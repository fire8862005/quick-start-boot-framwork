package org.dw.netty.core.handle;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.management.DistributedConnectionManager;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * 入站监控处理器
 * <p>
 * 收集入站消息的监控指标，如消息数量、大小、处理时间等。
 * 这些指标可用于系统监控、性能分析和告警。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class DuplexMetricsHandler extends ChannelDuplexHandler {

    /**
     * 监控配置属性
     */
    private final NettyProperties.MetricsProperties metricsProperties;
    private final Counter bytesRead;
    private final Counter bytesWritten;

    public DuplexMetricsHandler(NettyProperties nettyProperties, MeterRegistry meterRegistry, DistributedConnectionManager connectionManager) {
        Gauge.builder("netty.connections.total", connectionManager, DistributedConnectionManager::getAllConnectionIdsCount)
                .description("The number of total Netty connections")
                .register(meterRegistry);

        this.bytesRead = Counter.builder("netty.bytes.read")
                .description("The total number of bytes read from Netty channels")
                .register(meterRegistry);

        this.bytesWritten = Counter.builder("netty.bytes.written")
                .description("The total number of bytes written to Netty channels")
                .register(meterRegistry);
        this.metricsProperties = nettyProperties.getMetrics();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        try {
            if (!metricsProperties.isEnabled()) {
                // 如果监控功能禁用，直接传递消息
                super.channelRead(ctx, msg);
                return;
            }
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
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        try {
            if (!metricsProperties.isEnabled()) {
                // 如果监控功能禁用，直接传递消息
                super.write(ctx, msg, promise);
                return;
            }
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
} 