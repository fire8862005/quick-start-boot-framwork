package org.dw.netty.core.config;

import com.google.protobuf.GeneratedMessageV3;

import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.BusinessMessageHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.management.DistributedConnectionManager;
import org.dw.netty.core.protocol.support.MessageMapperContainer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import lombok.extern.slf4j.Slf4j;

/**
 * Netty入站处理器自动配置类
 * <p>
 * 负责配置Netty入站处理器相关的Bean，包括：
 * - 连接管理处理器
 * - 异常处理器
 * - 健康检查处理器 
 * - 空闲连接管理处理器
 * - 日志记录处理器
 * - 指标收集处理器
 * - 消息分发处理器
 * - 流量控制处理器
 * <p>
 * 编解码器相关配置已移至{@link NettyCodecConfiguration}
 *
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
@Configuration
@Import({
        MetricsConfiguration.class // 只有在类路径上有 MeterRegistry 时才会导入
})
public class NettyHandlerConfiguration {

    /**
     * 配置连接ID处理器 (无分布式管理)
     * <p>
     * 当连接管理模式为SIMPLE时使用
     *
     * @param properties Netty配置属性
     * @return 连接ID处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "SIMPLE")
    public SimpleConnectionIdHandler defaultConnectionIdHandler(NettyProperties properties) {
        log.info("配置连接ID处理器 (SIMPLE模式)");
        return new SimpleConnectionIdHandler(properties.getNodeId());
    }

    /**
     * 配置增强型连接ID处理器 (带分布式管理)
     * <p>
     * 当连接管理模式为DISTRIBUTED且有可用的分布式连接管理器时使用
     *
     * @param nettyProperties Netty配置属性
     * @param connectionManager 分布式连接管理器(Local/Redis)
     * @return 增强型连接ID处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "DISTRIBUTED")
    @ConditionalOnBean(DistributedConnectionManager.class)
    public SimpleConnectionIdHandler distributedConnectionIdHandler(
            NettyProperties nettyProperties,
            DistributedConnectionManager connectionManager) {

        log.info("配置增强型连接ID处理器 (DISTRIBUTED模式)");
        return new SimpleConnectionIdHandler(
                nettyProperties.getNodeId(),
                connectionManager);
    }
    
    /**
     * 创建全局异常处理器
     */
    @Bean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    /**
     * HTTP健康检查处理器
     * <p>
     * 专门处理HTTP协议的健康检查请求，用于负载均衡器健康检查。
     * 此处理器会在HTTP协议处理链中使用。
     *
     * @param nettyProperties Netty配置属性
     * @return HTTP健康检查处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.health-check-enabled", havingValue = "true", matchIfMissing = true)
    public HealthCheckHandler healthCheckHandler(NettyProperties nettyProperties) {
        return new HealthCheckHandler(nettyProperties);
    }

    /**
     * 创建http消息处理器
     */
    @Bean
    public HttpServerHandler httpServerHandler() {
        return new HttpServerHandler();
    }

    /**
     * 创建空闲状态事件处理器
     */
    @Bean
    public IdleStateEventHandler idleStateEventHandler(NettyProperties nettyProperties) {
        return new IdleStateEventHandler(nettyProperties);
    }
    
    /**
     * 创建入站日志处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.logging.enabled", havingValue = "true", matchIfMissing = true)
    public InboundLoggingHandler inboundLoggingHandler(NettyProperties nettyProperties) {
        return new InboundLoggingHandler(nettyProperties);
    }

    /**
     * 创建http traceId处理器
     */
    @Bean
    public HttpTraceIdExtractor httpTraceIdExtractor() {
        return new HttpTraceIdExtractor();
    }

    /**
     * 创建protobuf traceId处理器
     */
    @Bean
    public ProtobufTraceIdExtractor protobufTraceIdExtractor() {
        return new ProtobufTraceIdExtractor();
    }

    /**
     * 创建json traceId处理器
     */
    @Bean
    public JsonTraceIdExtractor jsonTraceIdExtractor() {
        return new JsonTraceIdExtractor();
    }

    /**
     * 创建string traceId处理器
     */
    @Bean
    public StringTraceIdExtractor stringTraceIdExtractor() {
        return new StringTraceIdExtractor();
    }

    /**
     * 创建Message业务处理器
     */
    @Bean
    public BusinessMessageHandler businessMessageHandler() {
        return new BusinessMessageHandler();
    }

    /**
     * 创建消息分发处理器
     */
    @Bean
    public MessageDispatcherHandler messageDispatcherHandler() {
        return new MessageDispatcherHandler();
    }
    
    /**
     * 创建流量控制处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.throttle.enabled", havingValue = "true", matchIfMissing = false)
    public ThrottleHandler throttleHandler(NettyProperties nettyProperties) {
        return new ThrottleHandler(nettyProperties);
    }

    /**
     * 创建protobuf消息处理器容器
     */
    @Bean
    public MessageMapperContainer<GeneratedMessageV3, Message> chainHandlerContainer() {
        return new MessageMapperContainer<>();
    }
} 