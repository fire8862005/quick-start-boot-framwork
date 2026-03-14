package org.dw.mqtt.transport.paho.v3.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.exception.MqttPublishException;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.support.MqttOperation;
import org.dw.mqtt.transport.paho.v3.support.PahoV3MqttExceptionTranslator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MqttV3AutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class, MqttV3AutoConfiguration.class))
            .withPropertyValues(
                    "spring.mqtt.connection.uris[0]=tcp://localhost:1883",
                    "spring.mqtt.inbound.client-id=test-inbound-v3",
                    "spring.mqtt.inbound.subscriptions[0].topic=test/#",
                    "spring.mqtt.inbound.auto-startup=false",
                    "spring.mqtt.outbound.client-id=test-outbound-v3");

    @Test
    void shouldLoadUnifiedGatewayAndTransportClient() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MqttTransportClient.class);
            assertThat(context).hasSingleBean(ProtocolGateway.class);
            assertThat(context).getBean(MqttExceptionTranslator.class).isInstanceOf(PahoV3MqttExceptionTranslator.class);
        });
    }

    @Test
    void shouldTranslateV3PublishException() {
        PahoV3MqttExceptionTranslator translator = new PahoV3MqttExceptionTranslator();

        var translated = translator.translate(
                new org.eclipse.paho.client.mqttv3.MqttException(org.eclipse.paho.client.mqttv3.MqttException.REASON_CODE_CLIENT_NOT_CONNECTED),
                MqttOperation.PUBLISH,
                java.util.Map.of("topic", "demo/topic"));

        assertThat(translated).isInstanceOf(MqttPublishException.class);
        assertThat(translated.getContext()).containsEntry("reasonCode",
                (int) org.eclipse.paho.client.mqttv3.MqttException.REASON_CODE_CLIENT_NOT_CONNECTED);
    }
}
