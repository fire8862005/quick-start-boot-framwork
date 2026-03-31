package org.dw.reliablemessage.benchmark.load;

import java.nio.file.Path;

/**
 * reliable-message benchmark 单场景命令行入口。
 */
public final class ReliableMessageLoadBenchmarkCliMain {

    private ReliableMessageLoadBenchmarkCliMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Math.max(Runtime.getRuntime().availableProcessors(), 1);
        int listenerConcurrency = intProperty("benchmark.listenerConcurrency", 1);
        ReliableMessageBenchmarkProvider provider = ReliableMessageBenchmarkProvider.from(System.getProperty("benchmark.provider", "kafka"));
        ReliableMessageBenchmarkScenario scenario = new ReliableMessageBenchmarkScenario(
                provider,
                intProperty("benchmark.senderThreads", Math.min(cpuCores, 4)),
                listenerConcurrency,
                intProperty("benchmark.topicPartitions", Math.max(1, listenerConcurrency)),
                intProperty("benchmark.businessThreads", Math.max(4, cpuCores)),
                intProperty("benchmark.batchCommitSize", 1),
                intProperty("benchmark.messageSize", 1024),
                intProperty("benchmark.warmupSeconds", 3),
                intProperty("benchmark.measureSeconds", 10),
                intProperty("benchmark.awaitSeconds", 20)
        );

        Path outputDirectory = Path.of(System.getProperty(
                "benchmark.outputDir",
                "target/benchmark-reports"));

        ReliableMessageBenchmarkExecution execution = new ReliableMessageBenchmarkScenarioRunner().run(scenario, outputDirectory);
        ReliableMessageBenchmarkResult result = execution.result();
        System.out.println("provider=" + provider.id());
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

    private static int intProperty(String key, int defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }
}
