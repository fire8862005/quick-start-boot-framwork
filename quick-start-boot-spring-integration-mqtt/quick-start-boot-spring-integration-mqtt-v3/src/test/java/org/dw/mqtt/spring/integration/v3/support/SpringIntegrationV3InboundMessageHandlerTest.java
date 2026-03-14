package org.dw.mqtt.spring.integration.v3.support;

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

class SpringIntegrationV3InboundMessageHandlerTest {

    @Test
    void shouldMapSpringMessageToInboundEnvelope() {
        Message<byte[]> message = MessageBuilder.withPayload("hello".getBytes(StandardCharsets.UTF_8))
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "device/001/up")
                .setHeader(MqttHeaders.RECEIVED_QOS, 1)
                .setHeader(MqttHeaders.RECEIVED_RETAINED, true)
                .setHeader(MqttHeaders.ID, 12)
                .setHeader("traceId", "trace-v3")
                .build();

        MqttInboundEnvelope envelope = SpringIntegrationV3InboundMessageHandler.toEnvelope("client-v3", message);

        assertThat(envelope.clientId()).isEqualTo("client-v3");
        assertThat(envelope.topic()).isEqualTo("device/001/up");
        assertThat(envelope.qos()).isEqualTo(1);
        assertThat(envelope.retained()).isTrue();
        assertThat(envelope.messageId()).isEqualTo(12);
        assertThat(new String(envelope.payload(), StandardCharsets.UTF_8)).isEqualTo("hello");
        assertThat(envelope.properties()).containsEntry("traceId", "trace-v3");
    }

    @Test
    void shouldBridgeErrorMessageToFailureHandler() {
        AtomicReference<MqttInboundEnvelope> capturedEnvelope = new AtomicReference<>();
        AtomicReference<Throwable> capturedFailure = new AtomicReference<>();
        InboundFailureHandler failureHandler = (envelope, failure) -> {
            capturedEnvelope.set(envelope);
            capturedFailure.set(failure);
        };

        SpringIntegrationV3ErrorMessageHandler handler =
                new SpringIntegrationV3ErrorMessageHandler("client-v3", failureHandler);

        Message<byte[]> failedMessage = MessageBuilder.withPayload("oops".getBytes(StandardCharsets.UTF_8))
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "device/error")
                .build();
        RuntimeException failure = new RuntimeException("boom");

        handler.handleMessage(new ErrorMessage(new MessagingException(failedMessage, "dispatch failed", failure), failedMessage));

        assertThat(capturedEnvelope.get()).isNotNull();
        assertThat(capturedEnvelope.get().topic()).isEqualTo("device/error");
        assertThat(capturedFailure.get()).hasMessageContaining("dispatch failed");
    }
}
