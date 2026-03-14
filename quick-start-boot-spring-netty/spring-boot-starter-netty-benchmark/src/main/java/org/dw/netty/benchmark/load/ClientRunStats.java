package org.dw.netty.benchmark.load;

/**
 * 压测客户端运行结果。
 */
public record ClientRunStats(
        long sentMessages,
        long completedMessages,
        long errorCount) {
}
