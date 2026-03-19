package org.dw.reliablemessage.benchmark.load;

/**
 * benchmark 资源采样结果。
 */
public record ReliableMessageResourceMetrics(
        double averageCpuLoad,
        double averageThreadCount
) {
}
