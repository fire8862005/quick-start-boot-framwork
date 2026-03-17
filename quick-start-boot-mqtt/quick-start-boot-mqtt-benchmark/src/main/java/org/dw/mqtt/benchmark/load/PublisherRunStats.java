package org.dw.mqtt.benchmark.load;

/**
 * benchmark publisher 运行结果。
 */
public record PublisherRunStats(long sentMessages, long errorCount) {
}
