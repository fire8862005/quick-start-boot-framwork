package org.dw.mqtt.benchmark.load;

/**
 * MQTT benchmark 时延摘要。
 */
public record MqttLatencyMetrics(
        long count,
        double meanMillis,
        double maxMillis,
        double p50Millis,
        double p95Millis,
        double p99Millis) {

    public static MqttLatencyMetrics empty() {
        return new MqttLatencyMetrics(0, 0, 0, 0, 0, 0);
    }
}
