package org.dw.mqtt.v3.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MqttV3PropertiesValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = { "a/#/b", "a+", "a\u0000b" })
    void shouldRejectInvalidSubscriptionFilters(String topic) {
        MqttV3Properties properties = validProperties();
        properties.getInbound().getSubscriptions().get(0).setTopic(topic);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectBlankConnectionUri() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setUris(new String[] { " " });
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectNonPositiveActionTimeoutMillis() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setActionTimeoutMillis(0);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("action-timeout-millis");
    }

    @Test
    void shouldAcceptValidConfiguration() {
        validate(validProperties());
    }

    @Test
    void shouldGenerateDistinctClientIdsWhenCleanSessionAndBlank() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().setClientId(" ");
        properties.getOutbound().setClientId(null);
        validate(properties);
        assertThat(properties.getInbound().getClientId()).startsWith("v3-in-").isNotBlank();
        assertThat(properties.getOutbound().getClientId()).startsWith("v3-out-").isNotBlank();
        assertThat(properties.getInbound().getClientId()).isNotEqualTo(properties.getOutbound().getClientId());
    }

    @Test
    void shouldRejectMissingOutboundClientIdForPersistentSession() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setCleanSession(false);
        properties.getOutbound().setClientId(null);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v3.outbound.client-id");
    }

    @Test
    void shouldRejectInvalidQos() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().getSubscriptions().get(0).setQos(3);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectInvalidOutboundDefaultQos() {
        MqttV3Properties properties = validProperties();
        properties.getOutbound().setDefaultQos(3);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("default-qos");
    }

    @Test
    void shouldRejectInvalidAllowedPattern() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().getAllowedTopicPatterns().add("a/#/b");
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldFailWhenConnectionUrisMissing() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setUris(null);

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v3.connection.uris");
    }

    @Test
    void shouldFailWhenInboundClientIdMissingForPersistentSession() {
        MqttV3Properties properties = validProperties();
        properties.getConnection().setCleanSession(false);
        properties.getInbound().setClientId(" ");

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v3.inbound.client-id");
    }

    @Test
    void shouldFailWhenInboundSubscriptionsMissing() {
        MqttV3Properties properties = validProperties();
        properties.getInbound().getSubscriptions().clear();

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v3.inbound.subscriptions");
    }

    @Test
    void shouldFailWhenInboundAndOutboundClientIdSame() {
        MqttV3Properties properties = validProperties();
        properties.getOutbound().setClientId(properties.getInbound().getClientId());

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("不能使用同一个 client-id");
    }

    private static void validate(MqttV3Properties properties) {
        new MqttV3PropertiesValidator(properties).afterPropertiesSet();
    }

    private static MqttV3Properties validProperties() {
        MqttV3Properties properties = new MqttV3Properties();
        properties.getConnection().setUris(new String[] { "tcp://localhost:1883" });
        properties.getInbound().setClientId("v3-in");
        properties.getOutbound().setClientId("v3-out");
        MqttV3Properties.Subscription subscription = new MqttV3Properties.Subscription();
        subscription.setTopic("devices/+/up");
        subscription.setQos(1);
        properties.getInbound().getSubscriptions().add(subscription);
        return properties;
    }

}
