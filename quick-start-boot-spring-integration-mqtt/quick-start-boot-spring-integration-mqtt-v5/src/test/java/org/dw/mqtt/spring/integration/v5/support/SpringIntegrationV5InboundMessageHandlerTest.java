package org.dw.mqtt.spring.integration.v5.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.dispatch.InboundFailureHandler;
import org.junit.jupiter.api.Test;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.ErrorMessage;
import org.springframework.messaging.support.MessageBuilder;

class SpringIntegrationV5InboundMessageHandlerTest {

    @Test
    void shouldMapSpringMessageToInboundEnvelope() {
        Message<byte[]> message = MessageBuilder.withPayload("hello".getBytes(StandardCharsets.UTF_8))
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "device/002/up")
                .setHeader(MqttHeaders.RECEIVED_QOS, 2)
                .setHeader(MqttHeaders.RECEIVED_RETAINED, false)
                .setHeader(MqttHeaders.ID, 21)
                .setHeader("traceId", "trace-v5")
                .build();

        MqttInboundEnvelope envelope = SpringIntegrationV5InboundMessageHandler.toEnvelope("client-v5", message);

        assertThat(envelope.clientId()).isEqualTo("client-v5");
        assertThat(envelope.topic()).isEqualTo("device/002/up");
        assertThat(envelope.qos()).isEqualTo(2);
        assertThat(envelope.retained()).isFalse();
        assertThat(envelope.messageId()).isEqualTo(21);
        assertThat(new String(envelope.payload(), StandardCharsets.UTF_8)).isEqualTo("hello");
        assertThat(envelope.properties()).containsEntry("traceId", "trace-v5");
    }

    @Test
    void shouldBridgeErrorMessageToFailureHandler() {
        AtomicReference<MqttInboundEnvelope> capturedEnvelope = new AtomicReference<>();
        AtomicReference<Throwable> capturedFailure = new AtomicReference<>();
        InboundFailureHandler failureHandler = (envelope, failure) -> {
            capturedEnvelope.set(envelope);
            capturedFailure.set(failure);
        };

        SpringIntegrationV5ErrorMessageHandler handler =
                new SpringIntegrationV5ErrorMessageHandler("client-v5", failureHandler);

        Message<byte[]> failedMessage = MessageBuilder.withPayload("oops".getBytes(StandardCharsets.UTF_8))
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "device/v5/error")
                .build();
        RuntimeException failure = new RuntimeException("boom");

        handler.handleMessage(new ErrorMessage(new MessagingException(failedMessage, "dispatch failed", failure), failedMessage));

        assertThat(capturedEnvelope.get()).isNotNull();
        assertThat(capturedEnvelope.get().topic()).isEqualTo("device/v5/error");
        assertThat(capturedFailure.get()).hasMessageContaining("dispatch failed");
    }
}
