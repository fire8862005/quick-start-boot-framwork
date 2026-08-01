package org.dw.netty.benchmark.load;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.dw.netty.benchmark.BenchmarkResult;
import org.dw.netty.benchmark.BenchmarkStageMetrics;

/**
 * benchmark 报告写入器。
 */
public final class BenchmarkReportWriter {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private BenchmarkReportWriter() {
    }

    public static Path write(BenchmarkResult result, Path outputDirectory) throws IOException {
        Files.createDirectories(outputDirectory);
        Path output = outputDirectory
            .resolve(result.scenario().scenarioId() + "-" + FORMATTER.format(LocalDateTime.now()) + ".md");
        Files.writeString(output, renderMarkdown(result));
        return output;
    }

    private static String renderMarkdown(BenchmarkResult result) {
        StringBuilder builder = new StringBuilder();
        builder.append("# Netty 并发 benchmark 报告").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- 场景：`").append(result.scenario().scenarioId()).append('`').append(System.lineSeparator());
        builder.append("- 协议：`")
            .append(result.scenario().protocol().propertyValue())
            .append('`')
            .append(System.lineSeparator());
        builder.append("- 模式：`")
            .append(result.scenario().mode().propertyValue())
            .append('`')
            .append(System.lineSeparator());
        builder.append("- 连接数：`")
            .append(result.scenario().connectionCount())
            .append('`')
            .append(System.lineSeparator());
        builder.append("- 每连接深度：`")
            .append(result.scenario().pipelineDepth())
            .append('`')
            .append(System.lineSeparator());
        builder.append("- 消息体大小：`")
            .append(result.scenario().messageSizeBytes())
            .append("B`")
            .append(System.lineSeparator());
        builder.append("- 线程配置：`boss=")
            .append(result.scenario().bossThreads())
            .append(", worker=")
            .append(result.scenario().workerThreads())
            .append(", business=")
            .append(result.scenario().businessThreads())
            .append("`")
            .append(System.lineSeparator())
            .append(System.lineSeparator());

        builder.append("## 摘要").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- 吞吐：`")
            .append(String.format("%.2f", result.throughputPerSecond()))
            .append(" msg/s`")
            .append(System.lineSeparator());
        builder.append("- 已发送：`").append(result.sentMessages()).append("`").append(System.lineSeparator());
        builder.append("- 已完成：`").append(result.completedMessages()).append("`").append(System.lineSeparator());
        builder.append("- 错误数：`").append(result.errorCount()).append("`").append(System.lineSeparator());
        builder.append("- 平均 CPU 负载：`")
            .append(String.format("%.4f", result.averageCpuLoad()))
            .append("`")
            .append(System.lineSeparator());
        builder.append("- 平均线程数：`")
            .append(String.format("%.2f", result.averageThreadCount()))
            .append("`")
            .append(System.lineSeparator());
        builder.append("- GC 次数增量：`").append(result.gcCountDelta()).append("`").append(System.lineSeparator());
        builder.append("- GC 时间增量：`").append(result.gcTimeMillisDelta()).append(" ms`").append(System.lineSeparator());
        builder.append("- accepted.total：`")
            .append(String.format("%.0f", result.acceptedConnections()))
            .append("`")
            .append(System.lineSeparator());
        builder.append("- active：`")
            .append(String.format("%.0f", result.activeConnections()))
            .append("`")
            .append(System.lineSeparator())
            .append(System.lineSeparator());

        builder.append("## 阶段时延").append(System.lineSeparator()).append(System.lineSeparator());
        appendMetricsTable(builder, "decode", result.decodeMetrics());
        appendMetricsTable(builder, "queueDelay", result.queueDelayMetrics());
        appendMetricsTable(builder, "dispatch", result.dispatchMetrics());
        appendMetricsTable(builder, "outboundWrite", result.outboundWriteMetrics());
        return builder.toString();
    }

    private static void appendMetricsTable(StringBuilder builder, String stage, BenchmarkStageMetrics metrics) {
        builder.append("### ").append(stage).append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| count | mean(ms) | max(ms) | p50(ms) | p95(ms) | p99(ms) |").append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- |").append(System.lineSeparator());
        builder.append("| ")
            .append(metrics.count())
            .append(" | ")
            .append(String.format("%.4f", metrics.meanMillis()))
            .append(" | ")
            .append(String.format("%.4f", metrics.maxMillis()))
            .append(" | ")
            .append(String.format("%.4f", metrics.p50Millis()))
            .append(" | ")
            .append(String.format("%.4f", metrics.p95Millis()))
            .append(" | ")
            .append(String.format("%.4f", metrics.p99Millis()))
            .append(" |")
            .append(System.lineSeparator())
            .append(System.lineSeparator());
    }

}
