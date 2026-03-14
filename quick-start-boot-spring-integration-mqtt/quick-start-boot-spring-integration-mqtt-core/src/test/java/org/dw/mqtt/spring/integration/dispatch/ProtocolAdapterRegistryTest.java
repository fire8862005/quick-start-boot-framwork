package org.dw.mqtt.spring.integration.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class ProtocolAdapterRegistryTest {

    @Test
    void shouldRouteToMatchedAdapter() {
        ProtocolAdapterRegistry registry = new ProtocolAdapterRegistry(
                List.of(new TestAdapter("device", "device/#"), new TestAdapter("sensor", "sensor/#")),
                properties());

        BusinessProtocolAdapter<?> adapter = registry.route(new MqttInboundEnvelope(
                "client-a",
                "sensor/001",
                "payload".getBytes(),
                1,
                false,
                11,
                Instant.now(),
                Map.of()));

        assertThat(adapter.protocolId()).isEqualTo("sensor");
    }

    @Test
    void shouldRejectDuplicateProtocolId() {
        assertThatThrownBy(() -> new ProtocolAdapterRegistry(
                List.of(new TestAdapter("dup", "device/#"), new TestAdapter("dup", "sensor/#")),
                properties()))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("重复的协议标识");
    }

    @Test
    void shouldRejectDuplicateInboundTopicPattern() {
        assertThatThrownBy(() -> new ProtocolAdapterRegistry(
                List.of(new TestAdapter("first", "demo/#"), new TestAdapter("second", "demo/#")),
                properties()))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("重复的入站主题模式");
    }

    private SpringIntegrationMqttProperties properties() {
        return new SpringIntegrationMqttProperties();
    }

    private static final class TestAdapter implements BusinessProtocolAdapter<String> {

        private final String protocolId;
        private final String pattern;

        private TestAdapter(String protocolId, String pattern) {
            this.protocolId = protocolId;
            this.pattern = pattern;
        }

        @Override
        public String protocolId() {
            return protocolId;
        }

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public List<String> inboundTopicPatterns() {
            return List.of(pattern);
        }

        @Override
        public boolean supports(MqttInboundEnvelope envelope) {
            return envelope.topic().startsWith(pattern.substring(0, pattern.indexOf('/')));
        }

        @Override
        public String decode(MqttInboundEnvelope envelope) {
            return envelope.topic();
        }

        @Override
        public MqttOutboundEnvelope encode(ProtocolSendRequest<String> request) {
            return MqttOutboundEnvelope.of(request.protocolId(), request.payload().getBytes(), 1, false);
        }
    }
}
