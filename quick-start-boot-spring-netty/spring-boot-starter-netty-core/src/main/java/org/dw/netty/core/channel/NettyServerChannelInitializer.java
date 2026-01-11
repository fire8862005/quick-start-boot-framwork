package org.dw.netty.core.channel;

import java.util.concurrent.TimeUnit;

import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.common.support.PipelineUtil;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty服务器通道初始化器
 * <p>
 * 负责初始化新连接的通道管道，添加各种处理器。
 * 处理器添加顺序很重要，通常应该按照以下顺序：
 * 1. 连接管理（连接ID分配、连接计数等）
 * 2. 协议检测（如果启用）
 * 3. 编解码器（特定于协议）
 * 4. 业务处理器
 * 5. 异常处理
 *
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
public class NettyServerChannelInitializer extends ChannelInitializer<SocketChannel> {

    // 基础组件
    private final NettyProperties nettyProperties;
    private final EventExecutorGroup businessGroup;
    private final ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory;
    
    // 通用处理器
    private final SimpleConnectionIdHandler inboundConnectionIdHandler;
    private final InboundLoggingHandler inboundLoggingHandler;
    private final DuplexMetricsHandler duplexMetricsHandler;
    private final HealthCheckHandler healthCheckHandler;
    private final ThrottleHandler inboundThrottleHandler;
    private final IdleStateEventHandler inboundIdleStateEventHandler;
    
    /**
     * 构造函数
     */
    public NettyServerChannelInitializer(
            ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory,
            NettyProperties nettyProperties,
            EventExecutorGroup businessGroup,
            SimpleConnectionIdHandler inboundConnectionIdHandler,
            InboundLoggingHandler inboundLoggingHandler,
            DuplexMetricsHandler duplexMetricsHandler,
            HealthCheckHandler healthCheckHandler,
            ThrottleHandler inboundThrottleHandler,
            IdleStateEventHandler inboundIdleStateEventHandler) {
        this.protocolDetectionHandlerFactory = protocolDetectionHandlerFactory;
        this.nettyProperties = nettyProperties;
        this.businessGroup = businessGroup;
        this.inboundConnectionIdHandler = inboundConnectionIdHandler;
        this.inboundLoggingHandler = inboundLoggingHandler;
        this.duplexMetricsHandler = duplexMetricsHandler;
        this.healthCheckHandler = healthCheckHandler;
        this.inboundThrottleHandler = inboundThrottleHandler;
        this.inboundIdleStateEventHandler = inboundIdleStateEventHandler;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        // 构建处理器链
        addConnectionManagement(ch);
        addMonitoringHandlers(ch);
        addIdleStateHandlers(ch);
        addProtocolDetection(ch);

        log.debug("通道初始化完成: {}", ch.id().asShortText());
    }
    
    /**
     * 添加连接管理处理器
     */
    private void addConnectionManagement(SocketChannel ch) {
        // 连接ID处理器
        PipelineUtil.addHandler(ch.pipeline(),"connectionId", inboundConnectionIdHandler);
    }
    
    /**
     * 添加监控相关处理器
     */
    private void addMonitoringHandlers(SocketChannel ch) {
        // 流量控制处理器
        if (inboundThrottleHandler != null && nettyProperties.getThrottle().isEnabled()) {
            PipelineUtil.addHandler(ch.pipeline(),"throttle", inboundThrottleHandler);
        }
        
        // 日志处理器
        if (nettyProperties.getLogging().isEnabled()) {
            PipelineUtil.addHandler(ch.pipeline(),"inboundLogging", inboundLoggingHandler);
        }
        
        // 指标处理器
        if (nettyProperties.getMetrics().isEnabled() && (duplexMetricsHandler != null)) {
            PipelineUtil.addHandler(ch.pipeline(),"inboundMetrics", duplexMetricsHandler);
        }

        //HTTP健康检查处理器 - 处理/health端点的请求
        PipelineUtil.addHandler(ch.pipeline(), "httpHealthCheck", healthCheckHandler);
    }
    
    /**
     * 添加空闲状态处理器
     */
    private void addIdleStateHandlers(SocketChannel ch) {
        long reader = nettyProperties.getIdleTime().getReader();
        long writer = nettyProperties.getIdleTime().getWriter();
        long all = nettyProperties.getIdleTime().getAll();
        
        if (reader > 0 || writer > 0 || all > 0) {
            PipelineUtil.addHandler(ch.pipeline(),"idleStateHandler",
                    new IdleStateHandler(reader, writer, all, TimeUnit.SECONDS));
            PipelineUtil.addHandler(ch.pipeline(),"idleEventHandler", inboundIdleStateEventHandler);
        }
    }
    
    /**
     * 添加协议检测处理器
     */
    private void addProtocolDetection(SocketChannel ch) {
        if (protocolDetectionHandlerFactory != null) {
            PipelineUtil.addHandler(ch.pipeline(),"protocolDetection", protocolDetectionHandlerFactory.createHandler());
        }
    }
} 