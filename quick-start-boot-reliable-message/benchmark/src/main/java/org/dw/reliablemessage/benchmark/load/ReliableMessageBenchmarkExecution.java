package org.dw.reliablemessage.benchmark.load;

/**
 * benchmark 执行结果。
 */
public record ReliableMessageBenchmarkExecution(
        ReliableMessageBenchmarkResult result,
        ReliableMessageBenchmarkReportFiles reportFiles
) {
}
