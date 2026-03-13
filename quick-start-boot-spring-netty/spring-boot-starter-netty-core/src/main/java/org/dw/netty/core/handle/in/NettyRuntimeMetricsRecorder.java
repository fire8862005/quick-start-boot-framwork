package org.dw.netty.core.handle.in;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Netty 运行时指标记录器。
 * <p>
 * 统一收口异常、协议映射失败、连接路由失败等框架运行时指标。
 */
public class NettyRuntimeMetricsRecorder {

    private final MeterRegistry meterRegistry;

    public NettyRuntimeMetricsRecorder(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * 记录异常总数。
     */
    public void recordException(String protocol,
                                NettyExceptionCategory category,
                                NettyExceptionHandlingAction action) {
        Counter.builder("netty.exceptions.total")
                .tag("protocol", safeTag(protocol))
                .tag("category", safeTag(category == null ? null : category.name()))
                .tag("action", safeTag(action == null ? null : action.name()))
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录协议消息映射失败次数。
     */
    public void recordMapperFailure(String protocol, String mapperKey, String reason) {
        Counter.builder("netty.protocol.mapper.failures.total")
                .tag("protocol", safeTag(protocol))
                .tag("mapperKey", safeTag(mapperKey))
                .tag("reason", safeTag(reason))
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录连接路由失败次数。
     */
    public void recordConnectionRouteFailure(String action) {
        Counter.builder("netty.connection.route.failures.total")
                .tag("action", safeTag(action))
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录入站统一预处理钩子执行次数。
     */
    public void recordInboundInterceptor(String protocol, String interceptor, String messageType) {
        Counter.builder("netty.inbound.interceptor.total")
                .tag("protocol", safeTag(protocol))
                .tag("interceptor", safeTag(interceptor))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录入站统一预处理钩子失败次数。
     */
    public void recordInboundInterceptorFailure(String protocol,
                                                String interceptor,
                                                String messageType,
                                                String failurePolicy) {
        Counter.builder("netty.inbound.interceptor.failures.total")
                .tag("protocol", safeTag(protocol))
                .tag("interceptor", safeTag(interceptor))
                .tag("messageType", safeTag(messageType))
                .tag("failurePolicy", safeTag(failurePolicy))
                .register(meterRegistry)
                .increment();
    }

    private String safeTag(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
