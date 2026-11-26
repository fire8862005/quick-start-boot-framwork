package org.dw.mqtt.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.mqtt.v3.config.MqttV3AutoConfiguration;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v5.config.MqttV5AutoConfiguration;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MqttDualStackAutoConfigurationTest {

    @Test
    void shouldStartWithBothProtocolStacks() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MqttV3AutoConfiguration.class, MqttV5AutoConfiguration.class))
            .withPropertyValues("spring.mqtt.v3.inbound.enabled=false", "spring.mqtt.v3.outbound.enabled=false",
                    "spring.mqtt.v5.inbound.enabled=false", "spring.mqtt.v5.outbound.enabled=false",
                    "spring.mqtt.v3.connection.uris=tcp://localhost:1883",
                    "spring.mqtt.v5.connection.uris=tcp://localhost:1883")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(MqttV3RawClient.class);
                assertThat(context).hasSingleBean(MqttV5RawClient.class);
            });
    }

    @Test
    void shouldAutoGenerateClientIdsInStatelessMode() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MqttV3AutoConfiguration.class, MqttV5AutoConfiguration.class))
            .withPropertyValues("spring.mqtt.v3.inbound.enabled=false", "spring.mqtt.v5.inbound.enabled=false",
                    "spring.mqtt.v3.connection.uris=tcp://localhost:1883",
                    "spring.mqtt.v5.connection.uris=tcp://localhost:1883")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(org.dw.mqtt.v3.config.MqttV3Properties.class).getOutbound().getClientId())
                    .startsWith("v3-out-");
                assertThat(context.getBean(org.dw.mqtt.v5.config.MqttV5Properties.class).getOutbound().getClientId())
                    .startsWith("v5-out-");
            });
    }

}
