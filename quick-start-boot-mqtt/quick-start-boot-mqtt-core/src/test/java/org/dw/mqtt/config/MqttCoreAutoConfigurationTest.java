package org.dw.mqtt.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.exception.MqttConfigurationException;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MqttCoreAutoConfigurationTest {

    @Test
    void shouldFailFastWhenNoTransportAdapterDetected() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class))
                .withPropertyValues(
                        "spring.mqtt.connection.uris[0]=tcp://localhost:1883",
                        "spring.mqtt.inbound.enabled=false",
                        "spring.mqtt.outbound.enabled=false")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(MqttConfigurationException.class);
                    assertThat(context.getStartupFailure()).hasMessageContaining("未检测到 MQTT 传输适配器");
                });
    }

    @Test
    void shouldFailFastWhenMultipleTransportAdaptersDetected() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class))
                .withPropertyValues(
                        "spring.mqtt.connection.uris[0]=tcp://localhost:1883",
                        "spring.mqtt.inbound.enabled=false",
                        "spring.mqtt.outbound.enabled=false")
                .withBean("firstTransportAdapter", MqttTransportAdapter.class, TestTransportAdapter::new)
                .withBean("secondTransportAdapter", MqttTransportAdapter.class, TestTransportAdapter::new)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(MqttConfigurationException.class);
                    assertThat(context.getStartupFailure()).hasMessageContaining("多个 MQTT 传输适配器");
                });
    }

    private static final class TestTransportAdapter implements MqttTransportAdapter {

        @Override
        public void connect() {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public PublishResult publish(MqttOutboundEnvelope envelope) {
            return new PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), 0, envelope.properties());
        }

        @Override
        public void subscribe(Collection<SubscriptionSpec> subscriptions) {
        }

        @Override
        public void unsubscribe(String topic) {
        }

        @Override
        public boolean isConnected() {
            return true;
        }
    }
}
