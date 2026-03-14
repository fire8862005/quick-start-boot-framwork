package org.dw.mqtt.transport.paho.v5.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.exception.MqttPublishException;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.support.MqttOperation;
import org.dw.mqtt.transport.paho.v5.support.PahoV5MqttExceptionTranslator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MqttV5AutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class, MqttV5AutoConfiguration.class))
            .withPropertyValues(
                    "spring.mqtt.connection.protocol-version=v5",
                    "spring.mqtt.connection.uris[0]=tcp://localhost:1883",
                    "spring.mqtt.inbound.client-id=test-inbound-v5",
                    "spring.mqtt.inbound.subscriptions[0].topic=test/#",
                    "spring.mqtt.inbound.auto-startup=false",
                    "spring.mqtt.outbound.client-id=test-outbound-v5");

    @Test
    void shouldLoadUnifiedGatewayAndTransportClient() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MqttTransportClient.class);
            assertThat(context).hasSingleBean(ProtocolGateway.class);
            assertThat(context).getBean(MqttExceptionTranslator.class).isInstanceOf(PahoV5MqttExceptionTranslator.class);
        });
    }

    @Test
    void shouldTranslateV5PublishException() {
        PahoV5MqttExceptionTranslator translator = new PahoV5MqttExceptionTranslator();

        var translated = translator.translate(
                new org.eclipse.paho.mqttv5.common.MqttException(org.eclipse.paho.mqttv5.common.MqttException.REASON_CODE_INVALID_RETURN_CODE),
                MqttOperation.PUBLISH,
                java.util.Map.of("topic", "demo/topic"));

        assertThat(translated).isInstanceOf(MqttPublishException.class);
        assertThat(translated.getContext()).containsEntry("reasonCode",
                org.eclipse.paho.mqttv5.common.MqttException.REASON_CODE_INVALID_RETURN_CODE);
    }
}
