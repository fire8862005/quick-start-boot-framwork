package org.dw.reliablemessage.benchmark.app;

/**
 * benchmark 消息载荷。
 *
 * @param runId       当前 benchmark 运行批次
 * @param sequence    单次运行内的递增序号
 * @param sentAtNanos 发送纳秒时间戳
 * @param content     固定长度载荷
 */
public record BenchmarkMessagePayload(
        String runId,
        long sequence,
        long sentAtNanos,
        String content
) {
}
