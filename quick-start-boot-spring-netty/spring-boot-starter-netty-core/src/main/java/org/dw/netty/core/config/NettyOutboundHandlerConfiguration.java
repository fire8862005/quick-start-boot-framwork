package org.dw.netty.core.config;

import java.util.List;

import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.handle.out.OutboundWriteMetricsHandler;
import org.dw.netty.api.outbound.OutboundMessageInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Netty出站处理器自动配置类
 * <p>
 * 负责配置Netty出站处理器相关的Bean，包括日志记录、指标收集和异常处理等。
 *
 * @author praying
 * @date 2024/06/25
 */
@Configuration
public class NettyOutboundHandlerConfiguration {

    /**
     * 创建出站日志处理器
     * <p>
     * 可通过 netty.outbound.logging.enabled=false 禁用
     */
    @Bean
    @ConditionalOnMissingBean(OutboundLoggingHandler.class)
    @ConditionalOnProperty(name = "netty.outbound.logging.enabled", havingValue = "true", matchIfMissing = true)
    public OutboundLoggingHandler outboundLoggingHandler(NettyProperties nettyProperties) {
        return new OutboundLoggingHandler(nettyProperties);
    }

    /**
     * 创建出站异常处理器
     * <p>
     * 可通过 netty.outbound.exception.enabled=false 禁用
     */
    @Bean
    @ConditionalOnMissingBean(OutboundExceptionHandler.class)
    @ConditionalOnProperty(name = "netty.outbound.exception.enabled", havingValue = "true", matchIfMissing = true)
    public OutboundExceptionHandler outboundExceptionHandler() {
        return new OutboundExceptionHandler();
    }

    /**
     * 创建出站写耗时指标处理器。
     */
    @Bean
    @ConditionalOnBean(NettyRuntimeMetricsRecorder.class)
    @ConditionalOnMissingBean(OutboundWriteMetricsHandler.class)
    @ConditionalOnProperty(name = "netty.metrics.enabled", havingValue = "true", matchIfMissing = true)
    public OutboundWriteMetricsHandler outboundWriteMetricsHandler(
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new OutboundWriteMetricsHandler(nettyRuntimeMetricsRecorder);
    }

    /**
     * 创建出站消息拦截器处理器
     * <p>
     * 只有当存在OutboundMessageInterceptor实现并且
     * netty.outbound.interceptor.enabled=true（默认为true）时才创建
     */
    @Bean
    @ConditionalOnMissingBean(OutboundMessageInterceptorHandler.class)
    @ConditionalOnBean(OutboundMessageInterceptor.class)
    @ConditionalOnProperty(name = "netty.outbound.interceptor.enabled", havingValue = "true", matchIfMissing = true)
    public OutboundMessageInterceptorHandler outboundMessageInterceptorHandler(
            List<OutboundMessageInterceptor<?>> interceptors) {
        return new OutboundMessageInterceptorHandler(interceptors);
    }

}
