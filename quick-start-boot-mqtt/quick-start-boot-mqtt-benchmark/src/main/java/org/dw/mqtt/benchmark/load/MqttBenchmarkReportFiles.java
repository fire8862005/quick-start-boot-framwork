package org.dw.mqtt.benchmark.load;

import java.nio.file.Path;

/**
 * benchmark 报告文件集合。
 */
public record MqttBenchmarkReportFiles(Path markdownReport, Path jsonReport) {
}
