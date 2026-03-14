package org.dw.netty.core.handle.in;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.common.metrics.NettyMetricsRecorder;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Netty 运行时指标记录器。
 * <p>
 * 统一收口异常、协议映射失败、连接路由失败等框架运行时指标。
 */
public class NettyRuntimeMetricsRecorder implements NettyMetricsRecorder {

    private final MeterRegistry meterRegistry;
    private final AtomicInteger activeConnections = new AtomicInteger(0);

    public NettyRuntimeMetricsRecorder(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        Gauge.builder("netty.connections.active", activeConnections, AtomicInteger::get)
                .description("The number of active Netty connections")
                .register(meterRegistry);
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

    /**
     * 记录连接接入次数，并同步维护活跃连接数。
     */
    public void recordConnectionAccepted() {
        activeConnections.incrementAndGet();
        Counter.builder("netty.connections.accepted.total")
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录连接关闭，递减活跃连接数。
     */
    public void recordConnectionClosed() {
        activeConnections.updateAndGet(value -> Math.max(0, value - 1));
    }

    /**
     * 记录消息进入业务线程池后的排队等待耗时。
     */
    public void recordDispatchQueueDelay(String protocol,
                                         String messageType,
                                         long duration,
                                         TimeUnit unit) {
        Timer.builder("netty.dispatch.queue.delay")
                .publishPercentiles(0.5, 0.95, 0.99)
                .tag("protocol", safeTag(protocol))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .record(duration, unit);
    }

    /**
     * 记录统一分发处理耗时。
     */
    public void recordDispatchHandleDuration(String protocol,
                                             String messageType,
                                             long duration,
                                             TimeUnit unit) {
        Timer.builder("netty.dispatch.handle.duration")
                .publishPercentiles(0.5, 0.95, 0.99)
                .tag("protocol", safeTag(protocol))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .record(duration, unit);
    }

    /**
     * 记录协议解码/映射为统一消息的耗时。
     */
    public void recordInboundDecodeDuration(String protocol,
                                            String messageType,
                                            long duration,
                                            TimeUnit unit) {
        Timer.builder("netty.inbound.decode.duration")
                .publishPercentiles(0.5, 0.95, 0.99)
                .tag("protocol", safeTag(protocol))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .record(duration, unit);
    }

    /**
     * 记录出站写完成耗时。
     */
    public void recordOutboundWriteDuration(String protocol,
                                            String messageType,
                                            long duration,
                                            TimeUnit unit) {
        Timer.builder("netty.outbound.write.duration")
                .publishPercentiles(0.5, 0.95, 0.99)
                .tag("protocol", safeTag(protocol))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .record(duration, unit);
    }

    /**
     * 记录消息分发错误总数。
     */
    public void recordDispatchError(String protocol, String messageType) {
        Counter.builder("netty.dispatch.errors.total")
                .tag("protocol", safeTag(protocol))
                .tag("messageType", safeTag(messageType))
                .register(meterRegistry)
                .increment();
    }

    private String safeTag(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
