package org.dw.netty.core.config;

import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.RawBinaryToMessageConverter;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.api.protocol.ProtocolMessageMapperRegistry;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistrar;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import lombok.extern.slf4j.Slf4j;

/**
 * Netty 入站处理器自动配置类。
 * <p>
 * 负责装配所有“协议无关但与入站处理相关”的处理器，例如：
 * 连接 ID、traceId 提取、全局异常处理、消息分发准备、消息分发、限流、日志和指标。
 */
@Slf4j
@Configuration
@Import({
        MetricsConfiguration.class
})
public class NettyHandlerConfiguration {

    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "SIMPLE", matchIfMissing = true)
    public SimpleConnectionIdHandler defaultConnectionIdHandler(
            @Qualifier("nettyResolvedNodeId") String nodeId,
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionAliasRegistry connectionAliasRegistry,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        log.info("配置连接ID处理器 (SIMPLE 模式)");
        return new SimpleConnectionIdHandler(
                nodeId,
                connectionRegistrationService,
                connectionAliasRegistry,
                nettyRuntimeMetricsRecorder);
    }

    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "DISTRIBUTED")
    @ConditionalOnBean(ConnectionRegistrationService.class)
    public SimpleConnectionIdHandler distributedConnectionIdHandler(
            @Qualifier("nettyResolvedNodeId") String nodeId,
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionAliasRegistry connectionAliasRegistry,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {

        log.info("配置增强型连接ID处理器 (DISTRIBUTED 模式)");
        return new SimpleConnectionIdHandler(
                nodeId,
                connectionRegistrationService,
                connectionAliasRegistry,
                nettyRuntimeMetricsRecorder);
    }

    @Bean
    public GlobalExceptionHandler globalExceptionHandler(
            ProtocolDefinitionRegistry protocolDefinitionRegistry,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new GlobalExceptionHandler(protocolDefinitionRegistry, nettyRuntimeMetricsRecorder);
    }

    @Bean
    @ConditionalOnProperty(name = "netty.health-check-enabled", havingValue = "true", matchIfMissing = true)
    public HealthCheckHandler healthCheckHandler(NettyProperties nettyProperties) {
        return new HealthCheckHandler(nettyProperties);
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.HTTP)
    public HttpServerHandler httpServerHandler() {
        return new HttpServerHandler();
    }

    @Bean
    public IdleStateEventHandler idleStateEventHandler(NettyProperties nettyProperties) {
        return new IdleStateEventHandler(nettyProperties);
    }

    @Bean
    @ConditionalOnProperty(name = "netty.logging.enabled", havingValue = "true", matchIfMissing = true)
    public InboundLoggingHandler inboundLoggingHandler(NettyProperties nettyProperties) {
        return new InboundLoggingHandler(nettyProperties);
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.HTTP)
    public HttpTraceIdExtractor httpTraceIdExtractor() {
        return new HttpTraceIdExtractor();
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtobufTraceIdExtractor protobufTraceIdExtractor() {
        return new ProtobufTraceIdExtractor();
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON)
    public JsonTraceIdExtractor jsonTraceIdExtractor() {
        return new JsonTraceIdExtractor();
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public StringTraceIdExtractor stringTraceIdExtractor() {
        return new StringTraceIdExtractor();
    }

    @Bean
    public MessageDispatcherHandler messageDispatcherHandler(
            MessageDispatchService messageDispatchService,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        // 真正把 Message 交给业务处理器执行的入口在这里。
        return new MessageDispatcherHandler(messageDispatchService, nettyRuntimeMetricsRecorder);
    }

    @Bean
    public MessageDispatchPreparationHandler messageDispatchPreparationHandler() {
        return new MessageDispatchPreparationHandler();
    }

    @Bean
    @ConditionalOnProperty(name = "netty.throttle.enabled", havingValue = "true", matchIfMissing = false)
    public ThrottleHandler throttleHandler(NettyProperties nettyProperties) {
        return new ThrottleHandler(nettyProperties);
    }

    @Bean
    public ProtocolMessageMapperRegistry protocolMessageMapperRegistry(
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        // 协议原生对象 -> 统一 Message 的映射关系统一走这里，避免散落在各协议定义中。
        if (nettyRuntimeMetricsRecorder == null) {
            return new ProtocolMessageMapperRegistry();
        }
        return new ProtocolMessageMapperRegistry(nettyRuntimeMetricsRecorder::recordMapperFailure);
    }

    @Bean
    public ProtocolMessageMapperRegistrar protocolMessageMapperRegistrar(
            ProtocolMessageMapperRegistry protocolMessageMapperRegistry,
            NettyProperties nettyProperties) {
        return new ProtocolMessageMapperRegistrar(protocolMessageMapperRegistry, nettyProperties);
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtobufToMessageConverter protobufToMessageConverter(
            ProtocolMessageMapperRegistry protocolMessageMapperRegistry,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new ProtobufToMessageConverter(protocolMessageMapperRegistry, nettyRuntimeMetricsRecorder);
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.BINARY)
    public RawBinaryToMessageConverter rawBinaryToMessageConverter(
            ProtocolMessageMapperRegistry protocolMessageMapperRegistry,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new RawBinaryToMessageConverter(protocolMessageMapperRegistry, nettyRuntimeMetricsRecorder);
    }
}
