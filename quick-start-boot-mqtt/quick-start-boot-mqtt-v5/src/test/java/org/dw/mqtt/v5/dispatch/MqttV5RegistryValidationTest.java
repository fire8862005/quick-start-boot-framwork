package org.dw.mqtt.v5.dispatch;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5Properties;
import org.junit.jupiter.api.Test;

class MqttV5RegistryValidationTest {

    @Test
    void shouldFailWhenAdapterProtocolIdDuplicated() {
        assertThatThrownBy(() -> new MqttV5ProtocolAdapterRegistry(List.of(adapter("demo"), adapter("demo"))))
            .isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("重复的 MQTT V5 协议标识");
    }

    @Test
    void shouldFailWhenHandlerPayloadTypeDuplicated() {
        assertThatThrownBy(
                () -> new MqttV5ProtocolMessageHandlerRegistry(List.of(handler(String.class), handler(String.class))))
            .isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("重复的 MQTT V5 业务消息处理器类型");
    }

    private static MqttV5BusinessProtocolAdapter<String> adapter(String protocolId) {
        return new MqttV5BusinessProtocolAdapter<>() {
            @Override
            public String protocolId() {
                return protocolId;
            }

            @Override
            public boolean supports(MqttV5InboundEnvelope envelope) {
                return false;
            }

            @Override
            public String decode(MqttV5InboundEnvelope envelope) {
                return "";
            }

            @Override
            public MqttV5OutboundEnvelope encode(MqttV5ProtocolSendRequest<String> request) {
                return new MqttV5OutboundEnvelope("demo/topic", new byte[0], 0, false, MqttV5Properties.empty());
            }
        };
    }

    private static <T> MqttV5ProtocolMessageHandler<T> handler(Class<T> payloadType) {
        return new MqttV5ProtocolMessageHandler<>() {
            @Override
            public Class<T> payloadType() {
                return payloadType;
            }

            @Override
            public void handle(T payload, MqttV5InboundEnvelope envelope) {
            }
        };
    }

}
