package org.dw.mqtt.benchmark.load;

import java.nio.file.Path;

/**
 * MQTT benchmark 单场景命令行入口。
 * <p>
 * 适合先验证单个参数组合能否跑通，再决定是否扩展到矩阵扫描。
 */
public final class MqttLoadBenchmarkCliMain {

    private MqttLoadBenchmarkCliMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Math.max(Runtime.getRuntime().availableProcessors(), 1);
        MqttBenchmarkTransport transport = MqttBenchmarkTransport.fromPropertyValue(
                System.getProperty("benchmark.transport", "paho-v3").trim());
        // 连接数、topic 数和 publisher 数默认跟随 CPU 核数，
        // 这样在大多数机器上能直接得到一组“不会太保守也不会过激”的起步参数。
        MqttBenchmarkScenario scenario = new MqttBenchmarkScenario(
                transport,
                intProperty("benchmark.connections", cpuCores),
                intProperty("benchmark.topics", cpuCores),
                intProperty("benchmark.messageSize", 1024),
                intProperty("benchmark.warmupSeconds", 10),
                intProperty("benchmark.measureSeconds", 30),
                intProperty("benchmark.targetMpsPerPublisher", 0),
                intProperty("benchmark.qos", 1),
                intProperty("benchmark.publisherCount", cpuCores));

        Path outputDirectory = Path.of(System.getProperty(
                "benchmark.outputDir",
                "target/benchmark-reports"));

        MqttBenchmarkExecution execution = new MqttBenchmarkScenarioRunner().run(scenario, outputDirectory);
        MqttBenchmarkResult result = execution.result();
        System.out.println("scenario=" + scenario.scenarioId());
        System.out.println("throughput=" + result.throughputPerSecond());
        System.out.println("sent=" + result.sentMessages());
        System.out.println("handled=" + result.handledMessages());
        System.out.println("pending=" + result.pendingMessages());
        System.out.println("errors=" + result.errorCount());
        System.out.println("cpu=" + result.averageCpuLoad());
        System.out.println("threads=" + result.averageThreadCount());
        System.out.println("e2e_p50=" + result.endToEndLatency().p50Millis());
        System.out.println("e2e_p95=" + result.endToEndLatency().p95Millis());
        System.out.println("e2e_p99=" + result.endToEndLatency().p99Millis());
        System.out.println("markdown=" + execution.reportFiles().markdownReport());
        System.out.println("json=" + execution.reportFiles().jsonReport());
    }

    /**
     * 统一处理 CLI 的整数参数，空值时回退到推荐默认值。
     */
    private static int intProperty(String key, int defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }
}
