package org.dw.mqtt.benchmark.load;

/**
 * MQTT benchmark 场景结果。
 */
public record MqttBenchmarkResult(
        MqttBenchmarkScenario scenario,
        long sentMessages,
        long handledMessages,
        long errorCount,
        double throughputPerSecond,
        double averageCpuLoad,
        double averageThreadCount,
        long gcCountDelta,
        long gcTimeMillisDelta,
        MqttLatencyMetrics endToEndLatency) {

    /**
     * 返回采样结束时“已发送但尚未完成处理”的消息差值。
     */
    public long pendingMessages() {
        return Math.max(0L, sentMessages - handledMessages);
    }

    /**
     * 当前场景是否处于无错误、无明显积压的稳定状态。
     */
    public boolean stable() {
        return errorCount == 0 && pendingMessages() == 0;
    }
}
