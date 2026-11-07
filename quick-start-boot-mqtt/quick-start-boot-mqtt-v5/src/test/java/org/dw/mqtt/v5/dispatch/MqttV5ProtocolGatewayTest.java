package org.dw.mqtt.v5.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.util.List;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5PublishResult;
import org.junit.jupiter.api.Test;

class MqttV5ProtocolGatewayTest {

    @SuppressWarnings("unchecked")
    @Test
    void shouldEncodePublishAndPreserveFailureCategories() {
        MqttV5BusinessProtocolAdapter<String> adapter = mock(MqttV5BusinessProtocolAdapter.class);
        when(adapter.protocolId()).thenReturn("test");
        MqttV5RawClient raw = mock(MqttV5RawClient.class);
        var gateway = new MqttV5ProtocolGateway(new MqttV5ProtocolAdapterRegistry(List.of(adapter)), raw);
        var request = MqttV5ProtocolSendRequest.of("test", "payload");
        var metadata = org.dw.mqtt.v5.model.MqttV5Properties.empty();
        var envelope = new MqttV5OutboundEnvelope("a/b", new byte[] { 1 }, 1, false, metadata);
        var result = new MqttV5PublishResult("a/b", 1, false, 7, metadata);
        when(adapter.encode(request)).thenReturn(envelope);
        when(raw.publish(envelope)).thenReturn(result);
        assertThat(gateway.send("test", "payload")).isSameAs(result);

        var cause = new IllegalArgumentException("encode");
        when(adapter.encode(request)).thenThrow(cause);
        assertThatThrownBy(() -> gateway.send(request)).isInstanceOfSatisfying(MqttException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.PROTOCOL);
            assertThat(error.isRetryable()).isFalse();
            assertThat(error.getCause()).isSameAs(cause);
        });
        var configuration = new MqttConfigurationException("adapter");
        doThrow(configuration).when(adapter).encode(request);
        assertThatThrownBy(() -> gateway.send(request)).isSameAs(configuration);
    }

}
