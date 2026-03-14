package org.dw.netty.benchmark;

import java.util.ArrayList;
import java.util.List;

/**
 * benchmark 场景配置。
 */
public record BenchmarkScenario(
        BenchmarkProtocol protocol,
        BenchmarkMode mode,
        int connectionCount,
        int pipelineDepth,
        int messageSizeBytes,
        int warmupSeconds,
        int measureSeconds,
        int bossThreads,
        int workerThreads,
        int businessThreads,
        int targetMessagesPerSecondPerConnection) {

    /**
     * 生成本地默认矩阵。
     */
    public static List<BenchmarkScenario> defaultMatrix(int cpuCores) {
        int normalizedCores = Math.max(cpuCores, 1);
        List<BenchmarkScenario> scenarios = new ArrayList<>();
        int[] connections = new int[]{1, normalizedCores, normalizedCores * 4, normalizedCores * 16};
        int[] depths = new int[]{1, 4, 16};
        int[] messageSizes = new int[]{256, 4096};
        int[] workerThreads = new int[]{normalizedCores, normalizedCores * 2};
        int[] businessThreads = new int[]{normalizedCores, normalizedCores * 2, normalizedCores * 4};
        for (BenchmarkProtocol protocol : List.of(BenchmarkProtocol.JSON, BenchmarkProtocol.STRING)) {
            for (BenchmarkMode mode : List.of(BenchmarkMode.COMMAND, BenchmarkMode.REQUEST)) {
                for (int connectionCount : connections) {
                    for (int pipelineDepth : depths) {
                        for (int messageSize : messageSizes) {
                            for (int workerThreadCount : workerThreads) {
                                for (int businessThreadCount : businessThreads) {
                                    scenarios.add(new BenchmarkScenario(
                                            protocol,
                                            mode,
                                            connectionCount,
                                            pipelineDepth,
                                            messageSize,
                                            30,
                                            120,
                                            1,
                                            workerThreadCount,
                                            businessThreadCount,
                                            0));
                                }
                            }
                        }
                    }
                }
            }
        }
        return scenarios;
    }

    /**
     * 生成轻量冒烟场景。
     */
    public static BenchmarkScenario smoke(BenchmarkProtocol protocol, BenchmarkMode mode) {
        return new BenchmarkScenario(
                protocol,
                mode,
                2,
                2,
                256,
                1,
                2,
                1,
                2,
                2,
                0);
    }

    public String scenarioId() {
        return protocol.name().toLowerCase()
                + "-" + mode.name().toLowerCase()
                + "-c" + connectionCount
                + "-d" + pipelineDepth
                + "-m" + messageSizeBytes
                + "-w" + workerThreads
                + "-b" + businessThreads;
    }
}
