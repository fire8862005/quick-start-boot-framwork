package org.dw.mqtt.v3.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.junit.jupiter.api.Test;

class MqttV3InboundInterceptorTest {

    private final MqttV3Properties properties = new MqttV3Properties();

    private final MqttV3InboundEnvelope envelope = new MqttV3InboundEnvelope("in", "device/up", new byte[] { 1 }, 1,
            false, 1, null);

    @Test
    void shouldEnforcePayloadLimitAndTopicWhitelist() {
        var interceptor = new MqttV3PayloadValidationInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
        properties.getInbound().setMaxPayloadSize(0);
        assertThatThrownBy(() -> interceptor.intercept(envelope)).isInstanceOfSatisfying(MqttException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo("MQTT_V3_PAYLOAD_TOO_LARGE"));
        properties.getInbound().setMaxPayloadSize(1);
        properties.getInbound().getAllowedTopicPatterns().add("device/+");
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
        properties.getInbound().getAllowedTopicPatterns().clear();
        properties.getInbound().getAllowedTopicPatterns().add("other/#");
        assertThatThrownBy(() -> interceptor.intercept(envelope)).isInstanceOfSatisfying(MqttException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo("MQTT_V3_TOPIC_NOT_ALLOWED"));
    }

    @Test
    void shouldDisableRateLimitWhenConfiguredAsZero() {
        properties.getInbound().setMaxMessagesPerSecond(0);
        var interceptor = new MqttV3RateLimitInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
    }

    @Test
    void shouldAllowMessagesBelowRateLimit() {
        properties.getInbound().setMaxMessagesPerSecond(100);
        var interceptor = new MqttV3RateLimitInterceptor(properties);
        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
    }

}
