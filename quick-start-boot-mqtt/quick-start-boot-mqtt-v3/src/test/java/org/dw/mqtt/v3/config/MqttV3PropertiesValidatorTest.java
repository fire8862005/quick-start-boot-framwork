package org.dw.mqtt.v3.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class MqttV3PropertiesValidatorTest {

    @Test
    void shouldFailWhenConnectionUrisMissing() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setUris(null);

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v3.connection.uris");
    }

    @Test
    void shouldFailWhenInboundClientIdMissing() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().setClientId(" ");

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v3.inbound.client-id");
    }

    @Test
    void shouldFailWhenInboundSubscriptionsMissing() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().getSubscriptions().clear();

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("spring.mqtt.v3.inbound.subscriptions");
    }

    @Test
    void shouldFailWhenInboundAndOutboundClientIdSame() {
        MqttV3Properties properties = validProperties();
        properties.getOutbound().setClientId(properties.getInbound().getClientId());

        assertThatThrownBy(() -> validate(properties))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("不能使用同一个 client-id");
    }

    private static void validate(MqttV3Properties properties) {
        new MqttV3PropertiesValidator(properties).afterPropertiesSet();
    }

    private static MqttV3Properties validProperties() {
        MqttV3Properties properties = new MqttV3Properties();
        properties.getConnection().setUris(new String[]{"tcp://localhost:1883"});
        properties.getInbound().setClientId("v3-in");
        properties.getOutbound().setClientId("v3-out");
        MqttV3Properties.Subscription subscription = new MqttV3Properties.Subscription();
        subscription.setTopic("devices/+/up");
        subscription.setQos(1);
        properties.getInbound().getSubscriptions().add(subscription);
        return properties;
    }
}
