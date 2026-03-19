package org.dw.reliablemessage.benchmark.load;

import java.nio.file.Path;

/**
 * benchmark 报告文件位置。
 */
public record ReliableMessageBenchmarkReportFiles(
        Path markdownReport,
        Path jsonReport
) {
}
