package org.dw.reliablemessage.api.observability;

import java.util.Map;

/**
 * 可靠消息 trace 上下文桥接 SPI。
 * <p>
 * core / transport 层只依赖这组最小能力：
 * 1. 采集当前线程的 trace 传播字段；
 * 2. 在消费或异步回调线程恢复这组 trace 上下文。
 */
public interface ReliableMessageTraceContextBridge {

    ReliableMessageTraceContextBridge NO_OP = new ReliableMessageTraceContextBridge() {
    };

    /**
     * 捕获当前线程上的 trace 传播字段。
     *
     * @return 可直接写入 MQ header/property 的上下文字段
     */
    default Map<String, String> captureCurrentContext() {
        return Map.of();
    }

    /**
     * 在当前线程恢复一组 trace 上下文。
     *
     * @param attributes 传播字段
     * @return 可关闭作用域
     */
    default TraceScope openScope(Map<String, String> attributes) {
        return NoopTraceScope.INSTANCE;
    }

    /**
     * trace 线程作用域。
     */
    @FunctionalInterface
    interface TraceScope extends AutoCloseable {

        @Override
        void close();
    }

    enum NoopTraceScope implements TraceScope {
        INSTANCE;

        @Override
        public void close() {
        }
    }
}
