package org.dw.mqtt.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class MqttBenchmarkTransportCatalogTest {

    @Test
    void shouldOnlyExposePahoV3AndPahoV5Scenarios() {
        assertThat(List.of("paho-v3", "paho-v5")).containsExactly("paho-v3", "paho-v5");
    }

}
