package org.dw.mqtt.v3.dispatch;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.junit.jupiter.api.Test;

class MqttV3RegistryValidationTest {

    @Test
    void shouldFailWhenAdapterProtocolIdDuplicated() {
        assertThatThrownBy(() -> new MqttV3ProtocolAdapterRegistry(List.of(adapter("demo"), adapter("demo"))))
            .isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("重复的 MQTT V3 协议标识");
    }

    @Test
    void shouldFailWhenHandlerPayloadTypeDuplicated() {
        assertThatThrownBy(
                () -> new MqttV3ProtocolMessageHandlerRegistry(List.of(handler(String.class), handler(String.class))))
            .isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("重复的 MQTT V3 业务消息处理器类型");
    }

    private static MqttV3BusinessProtocolAdapter<String> adapter(String protocolId) {
        return new MqttV3BusinessProtocolAdapter<>() {
            @Override
            public String protocolId() {
                return protocolId;
            }

            @Override
            public boolean supports(MqttV3InboundEnvelope envelope) {
                return false;
            }

            @Override
            public String decode(MqttV3InboundEnvelope envelope) {
                return "";
            }

            @Override
            public MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<String> request) {
                return new MqttV3OutboundEnvelope("demo/topic", new byte[0], 0, false);
            }
        };
    }

    private static <T> MqttV3ProtocolMessageHandler<T> handler(Class<T> payloadType) {
        return new MqttV3ProtocolMessageHandler<>() {
            @Override
            public Class<T> payloadType() {
                return payloadType;
            }

            @Override
            public void handle(T payload, MqttV3InboundEnvelope envelope) {
            }
        };
    }

}
