package org.dw.mqtt.benchmark.load;

import java.util.List;

/**
 * MQTT benchmark 单场景配置。
 * <p>
 * 这里把 CLI、矩阵入口和测试里会用到的参数都收拢成不可变对象，
 * 这样既方便校验，也方便在报告中直接回显“本次到底跑了什么场景”。
 */
public record MqttBenchmarkScenario(
        MqttBenchmarkTransport transport,
        int connectionCount,
        int topicCount,
        int messageSizeBytes,
        int warmupSeconds,
        int measureSeconds,
        int targetMessagesPerSecondPerPublisher,
        int qos,
        int publisherCount) {

    public MqttBenchmarkScenario {
        if (transport == null) {
            throw new IllegalArgumentException("benchmark.transport 不能为空");
        }
        if (connectionCount <= 0) {
            throw new IllegalArgumentException("benchmark.connections 必须大于 0");
        }
        if (topicCount <= 0) {
            throw new IllegalArgumentException("benchmark.topics 必须大于 0");
        }
        if (messageSizeBytes < Long.BYTES) {
            throw new IllegalArgumentException("benchmark.messageSize 不能小于 8");
        }
        if (warmupSeconds < 0) {
            throw new IllegalArgumentException("benchmark.warmupSeconds 不能小于 0");
        }
        if (measureSeconds <= 0) {
            throw new IllegalArgumentException("benchmark.measureSeconds 必须大于 0");
        }
        if (targetMessagesPerSecondPerPublisher < 0) {
            throw new IllegalArgumentException("benchmark.targetMpsPerPublisher 不能小于 0");
        }
        if (qos < 0 || qos > 2) {
            throw new IllegalArgumentException("benchmark.qos 必须在 0 到 2 之间");
        }
        if (publisherCount <= 0) {
            throw new IllegalArgumentException("benchmark.publisherCount 必须大于 0");
        }
        if (publisherCount > connectionCount) {
            throw new IllegalArgumentException("benchmark.publisherCount 不能大于 benchmark.connections");
        }
    }

    /**
     * 生成轻量 smoke 场景。
     */
    public static MqttBenchmarkScenario smoke(MqttBenchmarkTransport transport) {
        return new MqttBenchmarkScenario(transport, 1, 1, 256, 1, 3, 0, 1, 1);
    }

    /**
     * 生成首版推荐矩阵，用于观察 QoS、消息体大小和并发度变化对结果的影响。
     */
    public static List<MqttBenchmarkScenario> defaultMatrix(MqttBenchmarkTransport transport,
                                                            int cpuCores,
                                                            int warmupSeconds,
                                                            int measureSeconds) {
        int base = Math.max(1, Math.min(cpuCores, 8));
        int higher = Math.max(base + 4, base * 2);
        return List.of(
                new MqttBenchmarkScenario(transport, base, base, 1024, warmupSeconds, measureSeconds, 0, 1, base),
                new MqttBenchmarkScenario(transport, base, base, 1024, warmupSeconds, measureSeconds, 0, 0, base),
                new MqttBenchmarkScenario(transport, base, base, 4096, warmupSeconds, measureSeconds, 0, 1, base),
                new MqttBenchmarkScenario(transport, higher, higher, 1024, warmupSeconds, measureSeconds, 0, 1, higher));
    }

    /**
     * 生成稳定区间扫描矩阵，只观察 QoS1 + 1024B 下连接数与 publisher 数增加后的变化。
     */
    public static List<MqttBenchmarkScenario> stabilityMatrix(MqttBenchmarkTransport transport,
                                                              int cpuCores,
                                                              int warmupSeconds,
                                                              int measureSeconds) {
        int base = Math.max(1, Math.min(cpuCores, 8));
        int stepOne = Math.max(base + 2, 10);
        int stepTwo = Math.max(base + 4, 12);
        int stepThree = Math.max(base + 6, 14);
        int higher = Math.max(base + 8, 16);
        return List.of(
                new MqttBenchmarkScenario(transport, base, base, 1024, warmupSeconds, measureSeconds, 0, 1, base),
                new MqttBenchmarkScenario(transport, stepOne, stepOne, 1024, warmupSeconds, measureSeconds, 0, 1, stepOne),
                new MqttBenchmarkScenario(transport, stepTwo, stepTwo, 1024, warmupSeconds, measureSeconds, 0, 1, stepTwo),
                new MqttBenchmarkScenario(transport, stepThree, stepThree, 1024, warmupSeconds, measureSeconds, 0, 1, stepThree),
                new MqttBenchmarkScenario(transport, higher, higher, 1024, warmupSeconds, measureSeconds, 0, 1, higher));
    }

    /**
     * 基于当前场景复制出指定时长的新场景，用于预热或正式采样。
     */
    public MqttBenchmarkScenario withDurations(int warmupSeconds, int measureSeconds) {
        return new MqttBenchmarkScenario(
                transport,
                connectionCount,
                topicCount,
                messageSizeBytes,
                warmupSeconds,
                measureSeconds,
                targetMessagesPerSecondPerPublisher,
                qos,
                publisherCount);
    }

    public String scenarioId() {
        // 场景 ID 同时用于控制台输出、报告文件名和矩阵汇总表，
        // 因此保持短而稳定，便于横向比较。
        return transport.propertyValue() + "-inbound"
                + "-c" + connectionCount
                + "-p" + publisherCount
                + "-t" + topicCount
                + "-m" + messageSizeBytes
                + "-q" + qos;
    }
}
