package org.dw.mqtt.spring.integration.dispatch;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class ProtocolMessageHandlerRegistryTest {

    @Test
    void shouldRejectDuplicateHandlerPayloadType() {
        assertThatThrownBy(() -> new ProtocolMessageHandlerRegistry(List.of(new StringHandler(), new AnotherStringHandler())))
                .isInstanceOf(MqttConfigurationException.class)
                .hasMessageContaining("重复的业务消息处理器类型");
    }

    private static final class StringHandler implements ProtocolMessageHandler<String> {

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public void handle(String payload, MqttInboundEnvelope envelope) {
        }
    }

    private static final class AnotherStringHandler implements ProtocolMessageHandler<String> {

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public void handle(String payload, MqttInboundEnvelope envelope) {
        }
    }
}
