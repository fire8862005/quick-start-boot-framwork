package org.dw.mqtt.benchmark.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

class MqttBenchmarkSmokeTest {

    private final MqttBenchmarkScenarioRunner runner = new MqttBenchmarkScenarioRunner();

    @ParameterizedTest
    @MethodSource("transports")
    void shouldRunSmokeScenarioAndGenerateReports(MqttBenchmarkTransport transport) throws Exception {
        Assumptions.assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "当前环境未提供 Docker，跳过 MQTT benchmark smoke");

        MqttBenchmarkExecution execution = runner.run(
                MqttBenchmarkScenario.smoke(transport),
                Path.of("quick-start-boot-mqtt", "quick-start-boot-mqtt-benchmark", "target", "benchmark-reports"));

        assertThat(execution.result().sentMessages()).isGreaterThan(0);
        assertThat(execution.result().handledMessages()).isGreaterThan(0);
        assertThat(execution.result().errorCount()).isEqualTo(0);
        assertThat(execution.reportFiles().markdownReport()).exists();
        assertThat(execution.reportFiles().jsonReport()).exists();
    }

    private static Stream<MqttBenchmarkTransport> transports() {
        return Stream.of(
                MqttBenchmarkTransport.PAHO_V3,
                MqttBenchmarkTransport.PAHO_V5,
                MqttBenchmarkTransport.SPRING_INTEGRATION_V3,
                MqttBenchmarkTransport.SPRING_INTEGRATION_V5);
    }
}
