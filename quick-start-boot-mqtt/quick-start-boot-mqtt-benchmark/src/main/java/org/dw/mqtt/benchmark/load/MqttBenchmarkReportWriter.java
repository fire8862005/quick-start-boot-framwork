package org.dw.mqtt.benchmark.load;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.fasterxml.jackson.databind.ObjectMapper;
import quick.start.boot.json.api.support.JsonMapperSettings;
import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * MQTT benchmark 报告写入器。
 */
public final class MqttBenchmarkReportWriter {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final ObjectMapper OBJECT_MAPPER = createObjectMapper();

    private MqttBenchmarkReportWriter() {
    }

    /**
     * 同时输出 markdown 和 json，分别服务于人工阅读和后续自动化处理。
     */
    public static MqttBenchmarkReportFiles write(MqttBenchmarkResult result, Path outputDirectory) throws IOException {
        Files.createDirectories(outputDirectory);
        String baseName = result.scenario().scenarioId() + "-" + FORMATTER.format(LocalDateTime.now());
        Path markdownReport = outputDirectory.resolve(baseName + ".md");
        Path jsonReport = outputDirectory.resolve(baseName + ".json");
        Files.writeString(markdownReport, renderMarkdown(result));
        OBJECT_MAPPER.writeValue(jsonReport.toFile(), result);
        return new MqttBenchmarkReportFiles(markdownReport, jsonReport);
    }

    private static String renderMarkdown(MqttBenchmarkResult result) {
        StringBuilder builder = new StringBuilder();
        builder.append("# MQTT 吞吐 benchmark 报告").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- 场景：`").append(result.scenario().scenarioId()).append('`').append(System.lineSeparator());
        builder.append("- 总连接数：`").append(result.scenario().connectionCount()).append('`').append(System.lineSeparator());
        builder.append("- Publisher 线程数：`").append(result.scenario().publisherCount()).append('`').append(System.lineSeparator());
        builder.append("- Topic 数：`").append(result.scenario().topicCount()).append('`').append(System.lineSeparator());
        builder.append("- 消息体大小：`").append(result.scenario().messageSizeBytes()).append("B`").append(System.lineSeparator());
        builder.append("- QoS：`").append(result.scenario().qos()).append('`').append(System.lineSeparator());
        builder.append("- 预热时长：`").append(result.scenario().warmupSeconds()).append("s`").append(System.lineSeparator());
        builder.append("- 采样时长：`").append(result.scenario().measureSeconds()).append("s`").append(System.lineSeparator());
        builder.append("- 每 publisher 限速：`").append(result.scenario().targetMessagesPerSecondPerPublisher()).append(" msg/s`")
                .append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## 摘要").append(System.lineSeparator()).append(System.lineSeparator());
        // `pendingMessages` 用来快速判断采样结束时是否已经出现尾部积压。
        builder.append("- 吞吐：`").append(String.format("%.2f", result.throughputPerSecond())).append(" msg/s`").append(System.lineSeparator());
        builder.append("- 已发送：`").append(result.sentMessages()).append("`").append(System.lineSeparator());
        builder.append("- 已处理：`").append(result.handledMessages()).append("`").append(System.lineSeparator());
        builder.append("- 未完成差值：`").append(result.pendingMessages()).append("`").append(System.lineSeparator());
        builder.append("- 错误数：`").append(result.errorCount()).append("`").append(System.lineSeparator());
        builder.append("- 稳定状态：`").append(result.stable() ? "是" : "否").append("`").append(System.lineSeparator());
        builder.append("- 平均 CPU 负载：`").append(String.format("%.4f", result.averageCpuLoad())).append("`").append(System.lineSeparator());
        builder.append("- 平均线程数：`").append(String.format("%.2f", result.averageThreadCount())).append("`").append(System.lineSeparator());
        builder.append("- GC 次数增量：`").append(result.gcCountDelta()).append("`").append(System.lineSeparator());
        builder.append("- GC 时间增量：`").append(result.gcTimeMillisDelta()).append(" ms`").append(System.lineSeparator())
                .append(System.lineSeparator());

        builder.append("## 端到端时延").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| count | mean(ms) | max(ms) | p50(ms) | p95(ms) | p99(ms) |").append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- |").append(System.lineSeparator());
        builder.append("| ").append(result.endToEndLatency().count())
                .append(" | ").append(String.format("%.4f", result.endToEndLatency().meanMillis()))
                .append(" | ").append(String.format("%.4f", result.endToEndLatency().maxMillis()))
                .append(" | ").append(String.format("%.4f", result.endToEndLatency().p50Millis()))
                .append(" | ").append(String.format("%.4f", result.endToEndLatency().p95Millis()))
                .append(" | ").append(String.format("%.4f", result.endToEndLatency().p99Millis()))
                .append(" |").append(System.lineSeparator());
        return builder.toString();
    }

    private static ObjectMapper createObjectMapper() {
        JsonMapperSettings settings = new JsonMapperSettings();
        settings.setPrettyPrint(true);
        return JsonObjectMapperFactory.createMapper(settings, java.util.List.of());
    }
}
