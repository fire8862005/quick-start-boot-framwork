package org.dw.reliablemessage.benchmark.load;

import java.util.List;

/**
 * 可靠消息 benchmark 场景。
 */
public record ReliableMessageBenchmarkScenario(ReliableMessageBenchmarkProvider provider, int senderThreads,
        int listenerConcurrency, int topicPartitions, int businessThreads, int batchCommitSize, int messageSize,
        int warmupSeconds, int measureSeconds, int awaitSeconds) {

    public String scenarioId() {
        return provider.id() + "-reliable-message-sync" + "-s" + senderThreads + "-c" + listenerConcurrency + "-p"
                + topicPartitions + "-b" + batchCommitSize + "-m" + messageSize;
    }

    public static ReliableMessageBenchmarkScenario smoke() {
        return smoke(ReliableMessageBenchmarkProvider.KAFKA);
    }

    public static ReliableMessageBenchmarkScenario smoke(ReliableMessageBenchmarkProvider provider) {
        int awaitSeconds = provider == ReliableMessageBenchmarkProvider.ROCKETMQ ? 30 : 10;
        return new ReliableMessageBenchmarkScenario(provider, 2, 1, 1, 4, 1, 256, 1, 2, awaitSeconds);
    }

    public static List<ReliableMessageBenchmarkScenario> defaultScenarios(ReliableMessageBenchmarkProvider provider,
            int cpuCores) {
        int cores = Math.max(cpuCores, 1);
        return List.of(
                new ReliableMessageBenchmarkScenario(provider, Math.min(cores, 4), 1, 1, Math.max(4, cores), 1, 256, 3,
                        10, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(cores * 2, 8), Math.min(cores, 4),
                        Math.min(cores, 4), Math.max(4, cores * 2), 10, 1024, 3, 10, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(cores * 2, 8), Math.min(cores, 4),
                        Math.min(cores, 4), Math.max(4, cores * 2), 50, 4096, 3, 10, 20));
    }

    public static List<ReliableMessageBenchmarkScenario> stabilityScenarios(ReliableMessageBenchmarkProvider provider,
            int cpuCores) {
        int cores = Math.max(cpuCores, 1);
        int businessThreads = Math.max(4, cores * 2);
        return List.of(new ReliableMessageBenchmarkScenario(provider, 4, 1, 1, businessThreads, 10, 1024, 5, 15, 20),
                new ReliableMessageBenchmarkScenario(provider, 6, 1, 1, businessThreads, 10, 1024, 5, 15, 20),
                new ReliableMessageBenchmarkScenario(provider, 8, 1, 1, businessThreads, 10, 1024, 5, 15, 20),
                new ReliableMessageBenchmarkScenario(provider, 10, 1, 1, businessThreads, 10, 1024, 5, 15, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(12, cores), 1, 1, businessThreads, 10, 1024, 5,
                        15, 20));
    }

    public static List<ReliableMessageBenchmarkScenario> partitionScenarios(ReliableMessageBenchmarkProvider provider,
            int cpuCores) {
        int cores = Math.max(cpuCores, 1);
        int businessThreads = Math.max(8, cores * 2);
        return List.of(
                new ReliableMessageBenchmarkScenario(provider, Math.min(12, cores), 1, 1, businessThreads, 10, 1024, 5,
                        15, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(12, cores), 2, 2, businessThreads, 10, 1024, 5,
                        15, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(12, cores), 4, 4, businessThreads, 10, 1024, 5,
                        15, 20),
                new ReliableMessageBenchmarkScenario(provider, Math.min(16, cores * 2), 8, 8, businessThreads, 10, 1024,
                        5, 15, 20));
    }
}
