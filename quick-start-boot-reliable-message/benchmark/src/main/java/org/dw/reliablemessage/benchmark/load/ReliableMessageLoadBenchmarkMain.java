package org.dw.reliablemessage.benchmark.load;

import java.nio.file.Path;
import java.util.List;

/**
 * reliable-message benchmark 默认矩阵入口。
 */
public final class ReliableMessageLoadBenchmarkMain {

    private ReliableMessageLoadBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Math.max(Runtime.getRuntime().availableProcessors(), 1);
        String profile = System.getProperty("benchmark.profile", "default").trim();
        ReliableMessageBenchmarkProvider provider = ReliableMessageBenchmarkProvider.from(System.getProperty("benchmark.provider", "kafka"));
        Path outputDirectory = Path.of(System.getProperty(
                "benchmark.outputDir",
                "target/benchmark-reports"));
        List<ReliableMessageBenchmarkScenario> scenarios = resolveScenarios(provider, profile, cpuCores);
        ReliableMessageBenchmarkScenarioRunner runner = new ReliableMessageBenchmarkScenarioRunner();
        System.out.println("provider=" + provider.id() + ", profile=" + profile + ", scenarios=" + scenarios.size() + ", outputDir=" + outputDirectory);
        for (ReliableMessageBenchmarkScenario scenario : scenarios) {
            ReliableMessageBenchmarkExecution execution = runner.run(scenario, outputDirectory);
            System.out.println("scenario=" + execution.result().scenario().scenarioId()
                    + ", throughput=" + execution.result().throughputPerSecond()
                    + ", pending=" + execution.result().pendingMessages()
                    + ", markdown=" + execution.reportFiles().markdownReport());
        }
    }

    private static List<ReliableMessageBenchmarkScenario> resolveScenarios(ReliableMessageBenchmarkProvider provider,
                                                                           String profile,
                                                                           int cpuCores) {
        if ("stability".equalsIgnoreCase(profile)) {
            return ReliableMessageBenchmarkScenario.stabilityScenarios(provider, cpuCores);
        }
        if ("partition".equalsIgnoreCase(profile) || "multi-partition".equalsIgnoreCase(profile)) {
            return ReliableMessageBenchmarkScenario.partitionScenarios(provider, cpuCores);
        }
        return ReliableMessageBenchmarkScenario.defaultScenarios(provider, cpuCores);
    }
}
