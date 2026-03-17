package org.dw.mqtt.benchmark.load;

import java.nio.file.Path;
import java.time.Duration;

import org.dw.mqtt.benchmark.app.BenchmarkMetricsCollector;

/**
 * MQTT benchmark 场景执行器。
 */
public class MqttBenchmarkScenarioRunner {

    /**
     * 运行单个 benchmark 场景并输出报告。
     */
    public MqttBenchmarkExecution run(MqttBenchmarkScenario scenario, Path outputDirectory) throws Exception {
        try (MqttBenchmarkBroker broker = new MqttBenchmarkBroker()) {
            broker.start();
            warmup(scenario, broker.brokerUri());

            try (MqttBenchmarkServer server = MqttBenchmarkServer.start(scenario, broker.brokerUri());
                 SystemResourceSampler sampler = new SystemResourceSampler()) {
                server.awaitReady(Duration.ofSeconds(20));
                sampler.start();
                PublisherRunStats publisherRunStats = MqttLoadPublisherClient.run(
                        scenario,
                        broker.brokerUri(),
                        scenario.measureSeconds());
                server.metricsCollector().awaitHandledAtLeast(
                        publisherRunStats.sentMessages(),
                        Duration.ofSeconds(Math.max(10, scenario.measureSeconds())));
                SystemResourceSampler.ResourceSnapshot resourceSnapshot = sampler.stop();
                MqttBenchmarkResult result = buildResult(scenario, server.metricsCollector(), publisherRunStats, resourceSnapshot);
                MqttBenchmarkReportFiles reportFiles = MqttBenchmarkReportWriter.write(result, outputDirectory);
                return new MqttBenchmarkExecution(result, reportFiles);
            }
        }
    }

    private void warmup(MqttBenchmarkScenario scenario, String brokerUri) throws Exception {
        if (scenario.warmupSeconds() <= 0) {
            return;
        }
        MqttBenchmarkScenario warmupScenario = scenario.withDurations(0, scenario.warmupSeconds());
        try (MqttBenchmarkServer server = MqttBenchmarkServer.start(warmupScenario, brokerUri)) {
            server.awaitReady(Duration.ofSeconds(20));
            PublisherRunStats warmupStats = MqttLoadPublisherClient.run(warmupScenario, brokerUri, warmupScenario.measureSeconds());
            server.metricsCollector().awaitHandledAtLeast(
                    warmupStats.sentMessages(),
                    Duration.ofSeconds(Math.max(5, warmupScenario.measureSeconds())));
        }
    }

    private MqttBenchmarkResult buildResult(MqttBenchmarkScenario scenario,
                                            BenchmarkMetricsCollector collector,
                                            PublisherRunStats publisherRunStats,
                                            SystemResourceSampler.ResourceSnapshot resourceSnapshot) {
        long handledMessages = collector.handledMessages();
        long totalErrors = publisherRunStats.errorCount() + collector.errorCount();
        double throughput = handledMessages / (double) scenario.measureSeconds();
        return new MqttBenchmarkResult(
                scenario,
                publisherRunStats.sentMessages(),
                handledMessages,
                totalErrors,
                throughput,
                resourceSnapshot.averageCpuLoad(),
                resourceSnapshot.averageThreadCount(),
                resourceSnapshot.gcCountDelta(),
                resourceSnapshot.gcTimeMillisDelta(),
                collector.latencyMetrics());
    }
}
