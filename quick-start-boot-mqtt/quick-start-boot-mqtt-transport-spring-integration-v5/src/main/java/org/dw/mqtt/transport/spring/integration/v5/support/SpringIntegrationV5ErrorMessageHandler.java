package org.dw.mqtt.transport.spring.integration.v5.support;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.dispatch.InboundFailureHandler;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.ErrorMessage;

/**
 * MQTT v5 错误通道桥接处理器。
 * <p>
 * 负责把 Spring Integration v5 错误通道里的 ErrorMessage 转回框架统一失败入口。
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
            // 尽量把失败消息补齐回统一 envelope，这样失败事件里的 topic、messageId 等信息更完整。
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
