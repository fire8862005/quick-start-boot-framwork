package org.dw.mqtt.benchmark.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class MqttBenchmarkScenarioTest {

    @Test
    void shouldCreateDefaultMatrixCoveringQosPayloadAndConcurrencyDimensions() {
        List<MqttBenchmarkScenario> scenarios = MqttBenchmarkScenario.defaultMatrix(
                MqttBenchmarkTransport.PAHO_V3,
                8,
                5,
                15);

        assertThat(scenarios).hasSize(4);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::transport).containsOnly(MqttBenchmarkTransport.PAHO_V3);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::qos).contains(0, 1);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::messageSizeBytes).contains(1024, 4096);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::connectionCount).contains(8, 16);
    }

    @Test
    void shouldCreateStabilityMatrixWithFinerConnectionSteps() {
        List<MqttBenchmarkScenario> scenarios = MqttBenchmarkScenario.stabilityMatrix(
                MqttBenchmarkTransport.SPRING_INTEGRATION_V5,
                8,
                5,
                15);

        assertThat(scenarios).hasSize(5);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::transport).containsOnly(MqttBenchmarkTransport.SPRING_INTEGRATION_V5);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::qos).containsOnly(1);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::messageSizeBytes).containsOnly(1024);
        assertThat(scenarios).extracting(MqttBenchmarkScenario::connectionCount).containsExactly(8, 10, 12, 14, 16);
    }
}
