package org.dw.netty.benchmark;

/**
 * benchmark 场景结果。
 */
public record BenchmarkResult(
        BenchmarkScenario scenario,
        long sentMessages,
        long completedMessages,
        long errorCount,
        double throughputPerSecond,
        double averageCpuLoad,
        double averageThreadCount,
        long gcCountDelta,
        long gcTimeMillisDelta,
        double acceptedConnections,
        double activeConnections,
        BenchmarkStageMetrics decodeMetrics,
        BenchmarkStageMetrics queueDelayMetrics,
        BenchmarkStageMetrics dispatchMetrics,
        BenchmarkStageMetrics outboundWriteMetrics) {
}
