package org.dw.mqtt.v5.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class MqttV5PropertiesTest {

    @Test
    void shouldKeepStronglyTypedV5Properties() {
        MqttV5Properties properties = new MqttV5Properties(
                List.of(new MqttV5UserProperty("traceId", "t-1")),
                "reply/topic",
                "c-1".getBytes(StandardCharsets.UTF_8),
                "application/json",
                1,
                30L);

        assertThat(properties.userProperties()).containsExactly(new MqttV5UserProperty("traceId", "t-1"));
        assertThat(properties.responseTopic()).isEqualTo("reply/topic");
        assertThat(properties.correlationData()).containsExactly("c-1".getBytes(StandardCharsets.UTF_8));
        assertThat(properties.contentType()).isEqualTo("application/json");
        assertThat(properties.payloadFormatIndicator()).isEqualTo(1);
        assertThat(properties.messageExpiryIntervalSeconds()).isEqualTo(30L);
    }
}
