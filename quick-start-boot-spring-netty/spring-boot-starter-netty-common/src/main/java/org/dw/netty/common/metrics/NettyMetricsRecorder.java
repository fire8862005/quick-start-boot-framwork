package org.dw.netty.common.metrics;

import java.util.concurrent.TimeUnit;

/**
 * Netty 运行时指标记录接口。
 * <p>
 * 供 `common` 与 `core` 共享的指标记录抽象，避免 `common` 直接依赖 `core` 实现。
 */
public interface NettyMetricsRecorder {

    /**
     * 记录协议解码/映射为统一消息的耗时。
     */
    void recordInboundDecodeDuration(String protocol,
                                     String messageType,
                                     long duration,
                                     TimeUnit unit);
}
