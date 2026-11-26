package org.dw.mqtt.v5.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MqttV5PropertiesValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = { "a/#/b", "a+", "a\u0000b" })
    void shouldRejectInvalidSubscriptionFilters(String topic) {
        MqttV5Properties properties = validProperties();
        properties.getInbound().getSubscriptions().get(0).setTopic(topic);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectBlankConnectionUri() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setUris(new String[] { " " });
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectNonPositiveActionTimeoutMillis() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setActionTimeoutMillis(0);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("action-timeout-millis");
    }

    @Test
    void shouldAcceptValidConfiguration() {
        validate(validProperties());
    }

    @Test
    void shouldGenerateDistinctClientIdsWhenCleanStartAndZeroExpiry() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().setClientId(" ");
        properties.getOutbound().setClientId(null);
        properties.getConnection().setSessionExpiryIntervalSeconds(0L);
        validate(properties);
        assertThat(properties.getInbound().getClientId()).startsWith("v5-in-").isNotBlank();
        assertThat(properties.getOutbound().getClientId()).startsWith("v5-out-").isNotBlank();
        assertThat(properties.getInbound().getClientId()).isNotEqualTo(properties.getOutbound().getClientId());
    }

    @Test
    void shouldRejectMissingOutboundClientIdWhenSessionExpiryPositive() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setSessionExpiryIntervalSeconds(60L);
        properties.getOutbound().setClientId(null);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v5.outbound.client-id");
    }

    @Test
    void shouldRejectInvalidQos() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().getSubscriptions().get(0).setQos(3);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldRejectInvalidOutboundDefaultQos() {
        MqttV5Properties properties = validProperties();
        properties.getOutbound().setDefaultQos(3);
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("default-qos");
    }

    @Test
    void shouldRejectInvalidAllowedPattern() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().getAllowedTopicPatterns().add("a/#/b");
        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldFailWhenConnectionUrisMissing() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setUris(null);

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v5.connection.uris");
    }

    @Test
    void shouldFailWhenInboundClientIdMissingWhenCleanStartFalse() {
        MqttV5Properties properties = validProperties();
        properties.getConnection().setCleanStart(false);
        properties.getInbound().setClientId(" ");

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v5.inbound.client-id");
    }

    @Test
    void shouldFailWhenInboundSubscriptionsMissing() {
        MqttV5Properties properties = validProperties();
        properties.getInbound().getSubscriptions().clear();

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v5.inbound.subscriptions");
    }

    @Test
    void shouldFailWhenInboundAndOutboundClientIdSame() {
        MqttV5Properties properties = validProperties();
        properties.getOutbound().setClientId(properties.getInbound().getClientId());

        assertThatThrownBy(() -> validate(properties)).isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("不能使用同一个 client-id");
    }

    private static void validate(MqttV5Properties properties) {
        new MqttV5PropertiesValidator(properties).afterPropertiesSet();
    }

    private static MqttV5Properties validProperties() {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection().setUris(new String[] { "tcp://localhost:1883" });
        properties.getInbound().setClientId("v5-in");
        properties.getOutbound().setClientId("v5-out");
        MqttV5Properties.Subscription subscription = new MqttV5Properties.Subscription();
        subscription.setTopic("devices/+/up");
        subscription.setQos(1);
        properties.getInbound().getSubscriptions().add(subscription);
        return properties;
    }

}
