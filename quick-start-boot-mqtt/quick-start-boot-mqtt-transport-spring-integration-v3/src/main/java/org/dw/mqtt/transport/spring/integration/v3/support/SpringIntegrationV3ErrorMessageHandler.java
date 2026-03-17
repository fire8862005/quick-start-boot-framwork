package org.dw.mqtt.transport.spring.integration.v3.support;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.dispatch.InboundFailureHandler;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.ErrorMessage;

/**
 * MQTT v3 错误通道桥接处理器。
 * <p>
 * 负责把 Spring Integration 错误通道上的 ErrorMessage 还原成框架统一的失败输入，
 * 再交给 {@link InboundFailureHandler} 处理。
 */
public class SpringIntegrationV3ErrorMessageHandler implements MessageHandler {

    private final String clientId;
    private final InboundFailureHandler inboundFailureHandler;

    public SpringIntegrationV3ErrorMessageHandler(String clientId, InboundFailureHandler inboundFailureHandler) {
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
            // 如果失败消息还停留在 Spring Message 形态，就尽量桥接回统一 envelope，方便失败事件携带更多上下文。
            return SpringIntegrationV3InboundMessageHandler.toEnvelope(clientId, failedMessage);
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
