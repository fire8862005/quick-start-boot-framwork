package org.dw.mqtt.spring.integration.v5.support;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.dispatch.InboundFailureHandler;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.ErrorMessage;

/**
 * MQTT v5 错误通道桥接处理器。
 */
public class SpringIntegrationV5ErrorMessageHandler implements MessageHandler {

    private final String clientId;
    private final InboundFailureHandler inboundFailureHandler;

    public SpringIntegrationV5ErrorMessageHandler(String clientId, InboundFailureHandler inboundFailureHandler) {
        this.clientId = clientId;
        this.inboundFailureHandler = inboundFailureHandler;
    }

    @Override
    public void handleMessage(Message<?> message) {
        if (!(message instanceof ErrorMessage errorMessage)) {
            return;
        }
        Throwable failure = errorMessage.getPayload();
        inboundFailureHandler.handle(extractEnvelope(errorMessage, failure), failure);
    }

    private MqttInboundEnvelope extractEnvelope(ErrorMessage errorMessage, Throwable failure) {
        Message<?> failedMessage = extractFailedMessage(errorMessage, failure);
        if (failedMessage == null) {
            return null;
        }
        if (failedMessage.getPayload() instanceof MqttInboundEnvelope envelope) {
            return envelope;
        }
        try {
            return SpringIntegrationV5InboundMessageHandler.toEnvelope(clientId, failedMessage);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private Message<?> extractFailedMessage(ErrorMessage errorMessage, Throwable failure) {
        if (failure instanceof MessagingException messagingException && messagingException.getFailedMessage() != null) {
            return messagingException.getFailedMessage();
        }
        return errorMessage.getOriginalMessage();
    }
}
