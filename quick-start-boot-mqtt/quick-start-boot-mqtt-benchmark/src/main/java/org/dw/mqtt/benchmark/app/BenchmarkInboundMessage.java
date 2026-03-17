package org.dw.mqtt.benchmark.app;

/**
 * benchmark 入站消息模型。
 *
 * @param sentAtNanos 发送时间戳
 * @param payloadSize 业务载荷字节数
 */
public record BenchmarkInboundMessage(long sentAtNanos, int payloadSize) {
}
