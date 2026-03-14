package org.dw.netty.benchmark;

/**
 * 单个阶段的时延摘要。
 */
public record BenchmarkStageMetrics(
        long count,
        double meanMillis,
        double maxMillis,
        double p50Millis,
        double p95Millis,
        double p99Millis) {

    public static BenchmarkStageMetrics empty() {
        return new BenchmarkStageMetrics(0, 0, 0, 0, 0, 0);
    }
}
