package org.dw.reliablemessage.benchmark.load;

/**
 * reliable-message benchmark 结果。
 */
public record ReliableMessageBenchmarkResult(
        ReliableMessageBenchmarkScenario scenario,
        long sentMessages,
        long handledMessages,
        long errorCount,
        double throughputPerSecond,
        double averageCpuLoad,
        double averageThreadCount,
        ReliableMessageLatencyMetrics endToEndLatency
) {

    public long pendingMessages() {
        return Math.max(0L, sentMessages - handledMessages);
    }

    public boolean stable() {
        return errorCount == 0 && pendingMessages() == 0;
    }
}
