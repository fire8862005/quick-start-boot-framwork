package org.dw.mqtt.benchmark.load;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * MQTT benchmark 矩阵入口。
 */
public final class MqttLoadBenchmarkMain {

    private MqttLoadBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Math.max(Runtime.getRuntime().availableProcessors(), 1);
        MqttBenchmarkTransport transport = MqttBenchmarkTransport.fromPropertyValue(
                System.getProperty("benchmark.transport", "paho-v3").trim());
        int warmupSeconds = intProperty("benchmark.warmupSeconds", 10);
        int measureSeconds = intProperty("benchmark.measureSeconds", 30);
        Path outputDirectory = Path.of(System.getProperty("benchmark.outputDir", "target/benchmark-reports"));
        String profile = System.getProperty("benchmark.profile", "default").trim().toLowerCase();

        List<MqttBenchmarkExecution> executions = new ArrayList<>();
        MqttBenchmarkScenarioRunner runner = new MqttBenchmarkScenarioRunner();
        for (MqttBenchmarkScenario scenario : scenarios(profile, transport, cpuCores, warmupSeconds, measureSeconds)) {
            MqttBenchmarkExecution execution = runner.run(scenario, outputDirectory);
            executions.add(execution);
            MqttBenchmarkResult result = execution.result();
            System.out.println("scenario=" + scenario.scenarioId()
                    + ", throughput=" + String.format("%.2f", result.throughputPerSecond())
                    + ", errors=" + result.errorCount()
                    + ", p95=" + String.format("%.4f", result.endToEndLatency().p95Millis()));
        }
        MqttBenchmarkReportFiles summaryReport = MqttBenchmarkSummaryReportWriter.write(executions, outputDirectory);
        System.out.println("summary_markdown=" + summaryReport.markdownReport());
        System.out.println("summary_json=" + summaryReport.jsonReport());
    }

    private static List<MqttBenchmarkScenario> scenarios(String profile,
                                                         MqttBenchmarkTransport transport,
                                                         int cpuCores,
                                                         int warmupSeconds,
                                                         int measureSeconds) {
        return switch (profile) {
            case "stability" -> MqttBenchmarkScenario.stabilityMatrix(transport, cpuCores, warmupSeconds, measureSeconds);
            case "default" -> MqttBenchmarkScenario.defaultMatrix(transport, cpuCores, warmupSeconds, measureSeconds);
            default -> throw new IllegalArgumentException("benchmark.profile 仅支持 default 或 stability");
        };
    }

    private static int intProperty(String key, int defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }
}
