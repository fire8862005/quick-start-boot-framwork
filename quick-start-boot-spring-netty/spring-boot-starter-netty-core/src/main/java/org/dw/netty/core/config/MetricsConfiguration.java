package org.dw.netty.core.config;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.management.DistributedConnectionManager;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@Configuration
@ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
public class MetricsConfiguration {

    /**
     * 创建注册指标表
     */
    @Bean
    public MeterRegistry simpleMeterRegistry() {
        return new SimpleMeterRegistry();
    }

    /**
     * 创建(出)入站指标处理器
     */
    @Bean
    @ConditionalOnProperty(name = "netty.metrics.enabled", havingValue = "true", matchIfMissing = true)
    public DuplexMetricsHandler duplexMetricsHandler(NettyProperties nettyProperties
            , MeterRegistry simpleMeterRegistry, DistributedConnectionManager connectionManager) {
        return new DuplexMetricsHandler(nettyProperties,simpleMeterRegistry,connectionManager);
    }
}