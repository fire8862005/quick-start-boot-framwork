package org.dw.mqtt.v5.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.junit.jupiter.api.Test;

class MqttV5InboundInterceptorTest {

    private final MqttV5Properties properties = new MqttV5Properties();

    private final MqttV5InboundEnvelope envelope = new MqttV5InboundEnvelope("in", "device/up", new byte[] { 1 }, 1,
            false, 1, null, org.dw.mqtt.v5.model.MqttV5Properties.empty());

    @Test
    void shouldEnforcePayloadLimitAndTopicWhitelist() {
        var interceptor = new MqttV5PayloadValidationInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
        properties.getInbound().setMaxPayloadSize(0);
        assertThatThrownBy(() -> interceptor.intercept(envelope)).isInstanceOfSatisfying(MqttException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo("MQTT_V5_PAYLOAD_TOO_LARGE"));
        properties.getInbound().setMaxPayloadSize(1);
        properties.getInbound().getAllowedTopicPatterns().add("device/+");
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
        properties.getInbound().getAllowedTopicPatterns().clear();
        properties.getInbound().getAllowedTopicPatterns().add("other/#");
        assertThatThrownBy(() -> interceptor.intercept(envelope)).isInstanceOfSatisfying(MqttException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo("MQTT_V5_TOPIC_NOT_ALLOWED"));
    }

    @Test
    void shouldDisableRateLimitWhenConfiguredAsZero() {
        properties.getInbound().setMaxMessagesPerSecond(0);
        var interceptor = new MqttV5RateLimitInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
    }

    @Test
    void shouldAllowMessagesBelowRateLimit() {
        properties.getInbound().setMaxMessagesPerSecond(100);
        var interceptor = new MqttV5RateLimitInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
    }

}
