package org.dw.mqtt.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class MqttPropertiesValidatorTest {

    @Test
    void shouldRejectMissingUris() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(false);
        properties.getOutbound().setEnabled(false);

        assertThatThrownBy(() -> new MqttPropertiesValidator(properties).afterPropertiesSet())
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("connection.uris");
    }

    @Test
    void shouldRejectSameClientIdForInboundAndOutbound() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getConnection().setUris(new String[]{"tcp://localhost:1883"});
        properties.getInbound().setClientId("demo-client");
        properties.getInbound().getSubscriptions().add(subscription("device/#", 1));
        properties.getOutbound().setClientId("demo-client");

        assertThatThrownBy(() -> new MqttPropertiesValidator(properties).afterPropertiesSet())
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("同一个 client-id");
    }

    @Test
    void shouldAcceptValidConfiguration() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getConnection().setUris(new String[]{"tcp://localhost:1883"});
        properties.getInbound().setEnabled(false);
        properties.getOutbound().setClientId("outbound-client");

        assertThatCode(() -> new MqttPropertiesValidator(properties).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    private MqttModuleProperties.Subscription subscription(String topic, int qos) {
        MqttModuleProperties.Subscription subscription = new MqttModuleProperties.Subscription();
        subscription.setTopic(topic);
        subscription.setQos(qos);
        return subscription;
    }
}
