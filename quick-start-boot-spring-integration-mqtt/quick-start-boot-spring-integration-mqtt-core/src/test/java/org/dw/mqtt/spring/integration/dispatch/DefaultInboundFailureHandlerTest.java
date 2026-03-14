package org.dw.mqtt.spring.integration.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class DefaultInboundFailureHandlerTest {

    @Test
    void shouldPublishFailureEventForGenericException() {
        AtomicReference<Object> publishedEvent = new AtomicReference<>();
        DefaultInboundFailureHandler handler = new DefaultInboundFailureHandler(publishedEvent::set);

        MqttInboundEnvelope envelope = new MqttInboundEnvelope(
                "client-a",
                "device/up",
                "payload".getBytes(),
                1,
                false,
                9,
                Instant.now(),
                Map.of());

        handler.handle(envelope, new IllegalStateException("boom"));

        assertThat(publishedEvent.get()).isInstanceOf(MqttInboundFailureEvent.class);
        MqttInboundFailureEvent event = (MqttInboundFailureEvent) publishedEvent.get();
        assertThat(event.getEnvelope()).isEqualTo(envelope);
        assertThat(event.getFailure()).hasMessageContaining("MQTT 入站分发失败");
    }

    @Test
    void shouldRethrowConfigurationException() {
        DefaultInboundFailureHandler handler = new DefaultInboundFailureHandler(event -> {
        });

        assertThatThrownBy(() -> handler.handle(null, new MqttConfigurationException("配置错误")))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("配置错误");
    }
}
