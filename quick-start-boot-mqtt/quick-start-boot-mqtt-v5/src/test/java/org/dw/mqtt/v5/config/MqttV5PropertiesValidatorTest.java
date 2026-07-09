package org.dw.mqtt.v5.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class MqttV5PropertiesValidatorTest {

    @Test
    void shouldFailWhenConnectionUrisMissing() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setUris(null);

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v5.connection.uris");
    }

    @Test
    void shouldFailWhenInboundClientIdMissing() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().setClientId(" ");

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v5.inbound.client-id");
    }

    @Test
    void shouldFailWhenInboundSubscriptionsMissing() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().getSubscriptions().clear();

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v5.inbound.subscriptions");
    }

    @Test
    void shouldFailWhenInboundAndOutboundClientIdSame() {
        MqttV5Properties properties = validProperties();
        properties.getOutbound().setClientId(properties.getInbound().getClientId());

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("不能使用同一个 client-id");
    }

    private static void validate(MqttV5Properties properties) {
        new MqttV5PropertiesValidator(properties).afterPropertiesSet();
    }

    private static MqttV5Properties validProperties() {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection().setUris(new String[]{"tcp://localhost:1883"});
        properties.getInbound().setClientId("v5-in");
        properties.getOutbound().setClientId("v5-out");
        MqttV5Properties.Subscription subscription = new MqttV5Properties.Subscription();
        subscription.setTopic("devices/+/up");
        subscription.setQos(1);
        properties.getInbound().getSubscriptions().add(subscription);
        return properties;
    }
}
