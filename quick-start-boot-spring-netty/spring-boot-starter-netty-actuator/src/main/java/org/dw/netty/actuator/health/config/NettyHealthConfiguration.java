package org.dw.netty.actuator.health.config;

import org.dw.netty.actuator.health.NettyConnectionHealthIndicator;
import org.dw.netty.actuator.health.NettyServerHealthIndicator;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.server.NettyServer;
import org.springframework.boot.actuate.autoconfigure.health.ConditionalOnEnabledHealthIndicator;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Netty健康检查自动配置类
 * <p>
 * 配置Netty服务器的健康检查指示器，用于集成Spring Boot Actuator。
 * 通过Actuator的/health端点暴露Netty服务器和连接的健康状态。
 * <p>
 * 注意：此配置类不再提供NettyHealthController，因为已经通过HttpHealthCheckHandler
 * 处理了直接发送到Netty端口的健康检查请求。
 *
 * @author praying
 * @date 2024/7/10
 * @description NettyHealthAutoConfiguration
 */
@Configuration
@ConditionalOnProperty(prefix = "netty", name = "health-check-enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnClass(name = "org.springframework.boot.actuate.health.HealthIndicator")
public class NettyHealthConfiguration {

    /**
     * 配置Netty服务器健康指示器
     * 用于Spring Boot Actuator集成
     */
    @Bean
    @ConditionalOnMissingBean(name = "nettyServerHealthIndicator")
    @ConditionalOnEnabledHealthIndicator("netty")
    public HealthIndicator nettyServerHealthIndicator(
            NettyServer nettyServer,
            ConnectionMessagingService connectionMessagingService) {
        return new NettyServerHealthIndicator(nettyServer, connectionMessagingService);
    }

    /**
     * 配置Netty连接健康指示器
     * 用于Spring Boot Actuator集成
     */
    @Bean
    @ConditionalOnBean(ConnectionMessagingService.class)
    @ConditionalOnMissingBean(name = "nettyConnectionHealthIndicator")
    @ConditionalOnEnabledHealthIndicator("nettyConnections")
    public HealthIndicator nettyConnectionHealthIndicator(ConnectionMessagingService connectionMessagingService) {
        return new NettyConnectionHealthIndicator(connectionMessagingService);
    }
}
