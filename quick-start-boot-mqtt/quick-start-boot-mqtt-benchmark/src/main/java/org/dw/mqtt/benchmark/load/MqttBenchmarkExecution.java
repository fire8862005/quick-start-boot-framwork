package org.dw.mqtt.benchmark.load;

/**
 * benchmark 执行结果与产物。
 */
public record MqttBenchmarkExecution(MqttBenchmarkResult result, MqttBenchmarkReportFiles reportFiles) {
}
