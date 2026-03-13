package org.dw.netty.core.config;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@Configuration
@ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
public class MetricsConfiguration {

    /**
     * 创建默认指标注册表。
     * <p>
     * 当业务方未显式提供 MeterRegistry 时，框架退回到 SimpleMeterRegistry。
     */
    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    public MeterRegistry simpleMeterRegistry() {
        return new SimpleMeterRegistry();
    }

    /**
     * 创建(出)入站指标处理器。
     */
    @Bean
    @ConditionalOnProperty(name = "netty.metrics.enabled", havingValue = "true", matchIfMissing = true)
    public DuplexMetricsHandler duplexMetricsHandler(
            NettyProperties nettyProperties,
            MeterRegistry meterRegistry,
            ConnectionMessagingService connectionMessagingService) {
        return new DuplexMetricsHandler(nettyProperties, meterRegistry, connectionMessagingService);
    }

    /**
     * 创建框架运行时指标记录器。
     * <p>
     * 用于统一记录异常、映射失败、连接路由失败等基础指标。
     */
    @Bean
    @ConditionalOnMissingBean
    public NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder(MeterRegistry meterRegistry) {
        return new NettyRuntimeMetricsRecorder(meterRegistry);
    }
}
