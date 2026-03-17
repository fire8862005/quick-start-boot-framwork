package org.dw.netty.core.transport;

import java.util.concurrent.TimeUnit;

import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.common.support.PipelineUtil;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;

import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TransportChannelConfigurator {

    private final NettyProperties nettyProperties;
    private final SslContext sslContext;
    private final SimpleConnectionIdHandler connectionIdHandler;
    private final InboundLoggingHandler inboundLoggingHandler;
    private final DuplexMetricsHandler duplexMetricsHandler;
    private final HealthCheckHandler healthCheckHandler;
    private final ThrottleHandler throttleHandler;
    private final IdleStateEventHandler idleStateEventHandler;

    public TransportChannelConfigurator(
            NettyProperties nettyProperties,
            SslContext sslContext,
            SimpleConnectionIdHandler connectionIdHandler,
            InboundLoggingHandler inboundLoggingHandler,
            DuplexMetricsHandler duplexMetricsHandler,
            HealthCheckHandler healthCheckHandler,
            ThrottleHandler throttleHandler,
            IdleStateEventHandler idleStateEventHandler) {
        this.nettyProperties = nettyProperties;
        this.sslContext = sslContext;
        this.connectionIdHandler = connectionIdHandler;
        this.inboundLoggingHandler = inboundLoggingHandler;
        this.duplexMetricsHandler = duplexMetricsHandler;
        this.healthCheckHandler = healthCheckHandler;
        this.throttleHandler = throttleHandler;
        this.idleStateEventHandler = idleStateEventHandler;
    }

    public void configure(SocketChannel channel) {
        // 公共传输段统一按 TLS -> 连接标识 -> 监控/日志/限流 -> idle 检测 的顺序拼接。
        addTlsHandler(channel);
        addConnectionHandlers(channel);
        addMonitoringHandlers(channel);
        addIdleHandlers(channel);
    }

    private void addTlsHandler(SocketChannel channel) {
        if (!nettyProperties.isUseTls()) {
            return;
        }
        if (sslContext == null) {
            throw new IllegalStateException("TLS is enabled but no SslContext bean is available");
        }
        // TLS 处理器必须放在 pipeline 最前面，确保后续所有协议处理都建立在解密后的字节流上。
        PipelineUtil.addHandler(channel.pipeline(), "ssl", sslContext.newHandler(channel.alloc()));
    }

    private void addConnectionHandlers(SocketChannel channel) {
        PipelineUtil.addHandler(channel.pipeline(), "connectionId", connectionIdHandler);
    }

    private void addMonitoringHandlers(SocketChannel channel) {
        if (nettyProperties.getThrottle().isEnabled()) {
            if (throttleHandler == null) {
                log.warn("Throttle is enabled but no ThrottleHandler bean is available");
            } else {
                PipelineUtil.addHandler(channel.pipeline(), "throttle", throttleHandler);
            }
        }

        if (nettyProperties.getLogging().isEnabled()) {
            if (inboundLoggingHandler == null) {
                log.warn("Inbound logging is enabled but no InboundLoggingHandler bean is available");
            } else {
                PipelineUtil.addHandler(channel.pipeline(), "inboundLogging", inboundLoggingHandler);
            }
        }

        if (nettyProperties.getMetrics().isEnabled()) {
            if (duplexMetricsHandler == null) {
                log.warn("Metrics is enabled but no DuplexMetricsHandler bean is available");
            } else {
                PipelineUtil.addHandler(channel.pipeline(), "inboundMetrics", duplexMetricsHandler);
            }
        }

        if (nettyProperties.isHealthCheckEnabled()) {
            if (healthCheckHandler == null) {
                log.warn("Health check is enabled but no HealthCheckHandler bean is available");
            } else {
                PipelineUtil.addHandler(channel.pipeline(), "httpHealthCheck", healthCheckHandler);
            }
        }
    }

    private void addIdleHandlers(SocketChannel channel) {
        long reader = nettyProperties.getIdleTime().getReader();
        long writer = nettyProperties.getIdleTime().getWriter();
        long all = nettyProperties.getIdleTime().getAll();
        if (reader <= 0 && writer <= 0 && all <= 0) {
            return;
        }
        // IdleStateHandler 只负责产生空闲事件，真正的关闭或心跳逻辑由 IdleStateEventHandler 决定。
        PipelineUtil.addHandler(channel.pipeline(), "idleStateHandler",
                new IdleStateHandler(reader, writer, all, TimeUnit.SECONDS));
        PipelineUtil.addHandler(channel.pipeline(), "idleEventHandler", idleStateEventHandler);
    }
}
