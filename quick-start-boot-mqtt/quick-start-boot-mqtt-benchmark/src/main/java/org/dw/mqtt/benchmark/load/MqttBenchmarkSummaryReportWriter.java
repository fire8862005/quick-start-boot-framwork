package org.dw.mqtt.benchmark.load;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import quick.start.boot.json.api.support.JsonMapperSettings;
import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * MQTT benchmark 矩阵汇总报告写入器。
 */
public final class MqttBenchmarkSummaryReportWriter {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final ObjectMapper OBJECT_MAPPER = createObjectMapper();

    private MqttBenchmarkSummaryReportWriter() {
    }

    /**
     * 输出矩阵汇总，方便快速筛出“吞吐最好”和“稳定性开始恶化”的场景。
     */
    public static MqttBenchmarkReportFiles write(List<MqttBenchmarkExecution> executions, Path outputDirectory) throws IOException {
        Files.createDirectories(outputDirectory);
        String baseName = "matrix-summary-" + FORMATTER.format(LocalDateTime.now());
        Path markdownReport = outputDirectory.resolve(baseName + ".md");
        Path jsonReport = outputDirectory.resolve(baseName + ".json");
        List<MqttBenchmarkResult> results = executions.stream().map(MqttBenchmarkExecution::result).toList();
        Files.writeString(markdownReport, renderMarkdown(results));
        OBJECT_MAPPER.writeValue(jsonReport.toFile(), results);
        return new MqttBenchmarkReportFiles(markdownReport, jsonReport);
    }

    private static String renderMarkdown(List<MqttBenchmarkResult> results) {
        StringBuilder builder = new StringBuilder();
        builder.append("# MQTT benchmark 矩阵汇总").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| 场景 | 吞吐(msg/s) | 已发送 | 已处理 | 未完成差值 | 错误数 | 稳定 | CPU | p95(ms) | p99(ms) |").append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |").append(System.lineSeparator());
        for (MqttBenchmarkResult result : results) {
            builder.append("| ").append(result.scenario().scenarioId())
                    .append(" | ").append(String.format("%.2f", result.throughputPerSecond()))
                    .append(" | ").append(result.sentMessages())
                    .append(" | ").append(result.handledMessages())
                    .append(" | ").append(result.pendingMessages())
                    .append(" | ").append(result.errorCount())
                    .append(" | ").append(result.stable() ? "是" : "否")
                    .append(" | ").append(String.format("%.4f", result.averageCpuLoad()))
                    .append(" | ").append(String.format("%.4f", result.endToEndLatency().p95Millis()))
                    .append(" | ").append(String.format("%.4f", result.endToEndLatency().p99Millis()))
                    .append(" |").append(System.lineSeparator());
        }
        builder.append(System.lineSeparator());
        // 汇总结论只挑最有代表性的几个观察点，完整数据仍看上面的矩阵表。
        results.stream()
                .filter(MqttBenchmarkResult::stable)
                .max(Comparator.comparingDouble(MqttBenchmarkResult::throughputPerSecond))
                .ifPresent(result -> builder.append("- 吞吐最佳：`")
                        .append(result.scenario().scenarioId())
                        .append("`，约 `")
                        .append(String.format("%.2f", result.throughputPerSecond()))
                        .append(" msg/s`")
                        .append(System.lineSeparator()));
        results.stream()
                .filter(MqttBenchmarkResult::stable)
                .min(Comparator.comparingDouble(result -> result.endToEndLatency().p95Millis()))
                .ifPresent(result -> builder.append("- p95 最优：`")
                        .append(result.scenario().scenarioId())
                        .append("`，约 `")
                        .append(String.format("%.4f", result.endToEndLatency().p95Millis()))
                        .append(" ms`")
                        .append(System.lineSeparator()));
        results.stream()
                .filter(result -> !result.stable())
                .findFirst()
                .ifPresent(result -> builder.append("- 已出现明显积压：`")
                        .append(result.scenario().scenarioId())
                        .append("`，未完成差值约 `")
                        .append(result.pendingMessages())
                        .append("`")
                        .append(System.lineSeparator()));
        return builder.toString();
    }

    private static ObjectMapper createObjectMapper() {
        JsonMapperSettings settings = new JsonMapperSettings();
        settings.setPrettyPrint(true);
        return JsonObjectMapperFactory.createMapper(settings, List.of());
    }
}
