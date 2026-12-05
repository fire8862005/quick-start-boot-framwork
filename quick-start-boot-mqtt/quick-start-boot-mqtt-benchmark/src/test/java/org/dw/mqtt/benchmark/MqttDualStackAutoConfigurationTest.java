package org.dw.mqtt.benchmark;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.v3.config.MqttV3AutoConfiguration;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v5.config.MqttV5AutoConfiguration;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

    @Test
    void shouldDestroyDualStackClientsAndReleasePersistenceOnContextClose(@TempDir Path tempDir) throws Exception {
        String originalUserDir = System.getProperty("user.dir");
        AtomicReference<MqttV3RawClient> v3Ref = new AtomicReference<>();
        AtomicReference<MqttV5RawClient> v5Ref = new AtomicReference<>();
        try {
            System.setProperty("user.dir", tempDir.toString());
            new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttV3AutoConfiguration.class, MqttV5AutoConfiguration.class))
                .withPropertyValues("spring.mqtt.v3.connection.uris=tcp://localhost:1883",
                        "spring.mqtt.v3.connection.clean-session=false", "spring.mqtt.v3.inbound.auto-startup=false",
                        "spring.mqtt.v3.inbound.client-id=ctx-v3-in", "spring.mqtt.v3.outbound.client-id=ctx-v3-out",
                        "spring.mqtt.v3.inbound.subscriptions[0].topic=device/+/up",
                        "spring.mqtt.v5.connection.uris=tcp://localhost:1883",
                        "spring.mqtt.v5.connection.clean-start=false", "spring.mqtt.v5.inbound.auto-startup=false",
                        "spring.mqtt.v5.inbound.client-id=ctx-v5-in", "spring.mqtt.v5.outbound.client-id=ctx-v5-out",
                        "spring.mqtt.v5.inbound.subscriptions[0].topic=device/+/up")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    v3Ref.set(context.getBean(MqttV3RawClient.class));
                    v5Ref.set(context.getBean(MqttV5RawClient.class));
                });

            try (var dirs = Files.list(tempDir)) {
                assertThat(dirs).isEmpty();
            }
            assertThatThrownBy(() -> v3Ref.get().connect()).isInstanceOf(MqttConnectionException.class);
            assertThatThrownBy(() -> v5Ref.get().connect()).isInstanceOf(MqttConnectionException.class);
        }
        finally {
            System.setProperty("user.dir", originalUserDir);
        }
    }

}
