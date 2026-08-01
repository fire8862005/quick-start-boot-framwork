package org.dw.netty.benchmark.load;

import java.nio.file.Path;

import org.dw.netty.benchmark.BenchmarkResult;
import org.dw.netty.benchmark.BenchmarkScenario;
import org.dw.netty.benchmark.BenchmarkStageMetrics;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 框架 benchmark 场景执行器。
 * <p>
 * 统一封装“预热 -> 正式采样 -> 报告输出”的单场景执行流程。
 */
public class FrameworkBenchmarkScenarioRunner {

    /**
     * 运行单个场景并输出报告。
     */
    public BenchmarkResult run(BenchmarkScenario scenario, Path outputDirectory) throws Exception {
        warmup(scenario);

        try (SpringBenchmarkServer server = SpringBenchmarkServer.start(scenario);
                SystemResourceSampler sampler = new SystemResourceSampler()) {
            sampler.start();
            ClientRunStats clientRunStats = SocketLoadClient.run(scenario, server.host(), server.port(),
                    scenario.measureSeconds());
            SystemResourceSampler.ResourceSnapshot resourceSnapshot = sampler.stop();
            BenchmarkResult result = buildResult(scenario, server.meterRegistry(), clientRunStats, resourceSnapshot);
            BenchmarkReportWriter.write(result, outputDirectory);
            return result;
        }
    }

    private void warmup(BenchmarkScenario scenario) throws Exception {
        if (scenario.warmupSeconds() <= 0) {
            return;
        }
        try (SpringBenchmarkServer server = SpringBenchmarkServer.start(scenario)) {
            SocketLoadClient.run(scenario, server.host(), server.port(), scenario.warmupSeconds());
        }
    }

    private BenchmarkResult buildResult(BenchmarkScenario scenario, MeterRegistry meterRegistry,
            ClientRunStats clientRunStats, SystemResourceSampler.ResourceSnapshot resourceSnapshot) {
        long throughputBase = scenario.mode() == org.dw.netty.benchmark.BenchmarkMode.REQUEST
                ? clientRunStats.completedMessages() : clientRunStats.sentMessages();
        double throughput = scenario.measureSeconds() <= 0 ? 0 : throughputBase / (double) scenario.measureSeconds();
        String protocol = scenario.protocol().propertyValue();
        return new BenchmarkResult(scenario, clientRunStats.sentMessages(), clientRunStats.completedMessages(),
                clientRunStats.errorCount(), throughput, resourceSnapshot.averageCpuLoad(),
                resourceSnapshot.averageThreadCount(), resourceSnapshot.gcCountDelta(),
                resourceSnapshot.gcTimeMillisDelta(),
                MetricSnapshotReader.counter(meterRegistry, "netty.connections.accepted.total"),
                MetricSnapshotReader.gauge(meterRegistry, "netty.connections.active"),
                selectPrimaryStage(
                        MetricSnapshotReader.timer(meterRegistry, "netty.inbound.decode.duration", protocol,
                                "JsonBenchmarkCommandMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.inbound.decode.duration", protocol,
                                "JsonBenchmarkRequestMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.inbound.decode.duration", protocol,
                                "StringMessage")),
                selectPrimaryStage(
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.queue.delay", protocol,
                                "JsonBenchmarkCommandMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.queue.delay", protocol,
                                "JsonBenchmarkRequestMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.queue.delay", protocol,
                                "StringMessage")),
                selectPrimaryStage(
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.handle.duration", protocol,
                                "JsonBenchmarkCommandMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.handle.duration", protocol,
                                "JsonBenchmarkRequestMessage"),
                        MetricSnapshotReader.timer(meterRegistry, "netty.dispatch.handle.duration", protocol,
                                "StringMessage")),
                selectPrimaryStage(MetricSnapshotReader.timer(meterRegistry, "netty.outbound.write.duration", protocol,
                        "BenchmarkAckMessage"), BenchmarkStageMetrics.empty()));
    }

    private BenchmarkStageMetrics selectPrimaryStage(BenchmarkStageMetrics... metricsCandidates) {
        for (BenchmarkStageMetrics metrics : metricsCandidates) {
            if (metrics != null && metrics.count() > 0) {
                return metrics;
            }
        }
        return BenchmarkStageMetrics.empty();
    }

}
