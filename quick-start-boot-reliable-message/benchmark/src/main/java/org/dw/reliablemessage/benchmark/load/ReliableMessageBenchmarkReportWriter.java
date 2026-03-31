package org.dw.reliablemessage.benchmark.load;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * benchmark 报告输出器。
 */
public class ReliableMessageBenchmarkReportWriter {

    private static final DateTimeFormatter FILE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    public ReliableMessageBenchmarkReportFiles write(ReliableMessageBenchmarkResult result,
                                                     Path outputDirectory,
                                                     ObjectMapper objectMapper) throws IOException {
        Files.createDirectories(outputDirectory);
        String fileNamePrefix = result.scenario().scenarioId() + "-" + LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Path markdownPath = outputDirectory.resolve(fileNamePrefix + ".md");
        Path jsonPath = outputDirectory.resolve(fileNamePrefix + ".json");
        Files.writeString(markdownPath, renderMarkdown(result), StandardCharsets.UTF_8);
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonPath.toFile(), result);
        return new ReliableMessageBenchmarkReportFiles(markdownPath, jsonPath);
    }

    private String renderMarkdown(ReliableMessageBenchmarkResult result) {
        return """
                # Reliable Message Benchmark

                ## 场景

                - `provider`: %s
                - `scenarioId`: %s
                - `senderThreads`: %d
                - `listenerConcurrency`: %d
                - `topicPartitions`: %d
                - `businessThreads`: %d
                - `batchCommitSize`: %d
                - `messageSize`: %d
                - `warmupSeconds`: %d
                - `measureSeconds`: %d
                - `awaitSeconds`: %d

                ## 结果

                - `sentMessages`: %d
                - `handledMessages`: %d
                - `pendingMessages`: %d
                - `errorCount`: %d
                - `stable`: %s
                - `throughputPerSecond`: %.2f
                - `averageCpuLoad`: %.2f
                - `averageThreadCount`: %.2f

                ## 端到端时延

                - `meanMillis`: %.4f
                - `p50Millis`: %.4f
                - `p95Millis`: %.4f
                - `p99Millis`: %.4f
                - `maxMillis`: %.4f
                """.formatted(
                result.scenario().provider().id(),
                result.scenario().scenarioId(),
                result.scenario().senderThreads(),
                result.scenario().listenerConcurrency(),
                result.scenario().topicPartitions(),
                result.scenario().businessThreads(),
                result.scenario().batchCommitSize(),
                result.scenario().messageSize(),
                result.scenario().warmupSeconds(),
                result.scenario().measureSeconds(),
                result.scenario().awaitSeconds(),
                result.sentMessages(),
                result.handledMessages(),
                result.pendingMessages(),
                result.errorCount(),
                result.stable() ? "是" : "否",
                result.throughputPerSecond(),
                result.averageCpuLoad(),
                result.averageThreadCount(),
                result.endToEndLatency().meanMillis(),
                result.endToEndLatency().p50Millis(),
                result.endToEndLatency().p95Millis(),
                result.endToEndLatency().p99Millis(),
                result.endToEndLatency().maxMillis()
        );
    }
}
