package org.dw.netty.core.config;

import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.ProtocolExceptionResponseBuilder;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.NettyProtocolExceptionResponseBuilder;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistrar;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import lombok.extern.slf4j.Slf4j;

/**
 * Netty入站处理器自动配置类。
 *
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
@Configuration
@Import({
        MetricsConfiguration.class
})
public class NettyHandlerConfiguration {

    /**
     * 配置连接ID处理器（SIMPLE模式）。
     */
    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "SIMPLE", matchIfMissing = true)
    public SimpleConnectionIdHandler defaultConnectionIdHandler(
            @Qualifier("nettyResolvedNodeId") String nodeId,
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionAliasRegistry connectionAliasRegistry) {
        log.info("配置连接ID处理器 (SIMPLE 模式)");
        return new SimpleConnectionIdHandler(nodeId, connectionRegistrationService, connectionAliasRegistry);
    }

    /**
     * 配置增强型连接ID处理器（DISTRIBUTED模式）。
     */
    @Bean
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "DISTRIBUTED")
    @ConditionalOnBean(ConnectionRegistrationService.class)
    public SimpleConnectionIdHandler distributedConnectionIdHandler(
            @Qualifier("nettyResolvedNodeId") String nodeId,
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionAliasRegistry connectionAliasRegistry) {

        log.info("配置增强型连接ID处理器 (DISTRIBUTED 模式)");
        return new SimpleConnectionIdHandler(nodeId, connectionRegistrationService, connectionAliasRegistry);
    }

    @Bean
    public ProtocolExceptionResponseBuilder protocolExceptionResponseBuilder() {
        return new NettyProtocolExceptionResponseBuilder();
    }

    @Bean
    public GlobalExceptionHandler globalExceptionHandler(ProtocolExceptionResponseBuilder protocolExceptionResponseBuilder) {
        return new GlobalExceptionHandler(protocolExceptionResponseBuilder);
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
    @ConditionalOnNettyProtocol(ProtocolNames.JSON_V1)
    public JsonTraceIdExtractor jsonTraceIdExtractor() {
        return new JsonTraceIdExtractor();
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING_V1)
    public StringTraceIdExtractor stringTraceIdExtractor() {
        return new StringTraceIdExtractor();
    }

    @Bean
    public MessageDispatcherHandler messageDispatcherHandler(MessageDispatchService messageDispatchService) {
        return new MessageDispatcherHandler(messageDispatchService);
    }

    @Bean
    @ConditionalOnProperty(name = "netty.throttle.enabled", havingValue = "true", matchIfMissing = false)
    public ThrottleHandler throttleHandler(NettyProperties nettyProperties) {
        return new ThrottleHandler(nettyProperties);
    }
    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtobufMessageMapperRegistry protobufMessageMapperRegistry() {
        return new ProtobufMessageMapperRegistry();
    }

    @Bean
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtobufMessageMapperRegistrar protobufMessageMapperRegistrar(
            ProtobufMessageMapperRegistry protobufMessageMapperRegistry) {
        return new ProtobufMessageMapperRegistrar(protobufMessageMapperRegistry);
    }

}
