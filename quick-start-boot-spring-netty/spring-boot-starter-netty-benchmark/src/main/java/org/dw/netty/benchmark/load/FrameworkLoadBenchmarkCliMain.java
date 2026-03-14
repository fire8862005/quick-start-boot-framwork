package org.dw.netty.benchmark.load;

import java.nio.file.Path;

import org.dw.netty.benchmark.BenchmarkMode;
import org.dw.netty.benchmark.BenchmarkProtocol;
import org.dw.netty.benchmark.BenchmarkResult;
import org.dw.netty.benchmark.BenchmarkScenario;

/**
 * 单场景压测命令行入口。
 * <p>
 * 通过 JVM system properties 指定场景参数，适合本地快速复现单组并发基线。
 */
public final class FrameworkLoadBenchmarkCliMain {

    private FrameworkLoadBenchmarkCliMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Math.max(Runtime.getRuntime().availableProcessors(), 1);
        BenchmarkScenario scenario = new BenchmarkScenario(
                protocol(),
                mode(),
                intProperty("benchmark.connections", cpuCores),
                intProperty("benchmark.depth", 4),
                intProperty("benchmark.messageSize", 4096),
                intProperty("benchmark.warmupSeconds", 10),
                intProperty("benchmark.measureSeconds", 30),
                intProperty("benchmark.bossThreads", 1),
                intProperty("benchmark.workerThreads", cpuCores * 2),
                intProperty("benchmark.businessThreads", cpuCores * 2),
                intProperty("benchmark.targetMpsPerConnection", 0));

        Path outputDirectory = Path.of(System.getProperty(
                "benchmark.outputDir",
                "quick-start-boot-spring-netty/spring-boot-starter-netty-benchmark/target/benchmark-reports"));

        BenchmarkResult result = new FrameworkBenchmarkScenarioRunner().run(scenario, outputDirectory);
        System.out.println("scenario=" + scenario.scenarioId());
        System.out.println("throughput=" + result.throughputPerSecond());
        System.out.println("sent=" + result.sentMessages());
        System.out.println("completed=" + result.completedMessages());
        System.out.println("errors=" + result.errorCount());
        System.out.println("cpu=" + result.averageCpuLoad());
        System.out.println("threads=" + result.averageThreadCount());
        System.out.println("decode_p95=" + result.decodeMetrics().p95Millis());
        System.out.println("queue_p95=" + result.queueDelayMetrics().p95Millis());
        System.out.println("dispatch_p95=" + result.dispatchMetrics().p95Millis());
        System.out.println("write_p95=" + result.outboundWriteMetrics().p95Millis());
    }

    private static BenchmarkProtocol protocol() {
        return BenchmarkProtocol.valueOf(System.getProperty("benchmark.protocol", "json").trim().toUpperCase());
    }

    private static BenchmarkMode mode() {
        return BenchmarkMode.valueOf(System.getProperty("benchmark.mode", "request").trim().toUpperCase());
    }

    private static int intProperty(String key, int defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }
}
