package org.dw.mqtt.spring.integration.dispatch;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.dw.mqtt.spring.integration.exception.MqttConnectionException;
import org.dw.mqtt.spring.integration.exception.MqttException;
import org.dw.mqtt.spring.integration.exception.MqttExceptionCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 默认入站失败处理器。
 */
public class DefaultInboundFailureHandler implements InboundFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(DefaultInboundFailureHandler.class);

    private final ApplicationEventPublisher eventPublisher;

    public DefaultInboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void handle(MqttInboundEnvelope envelope, Throwable failure) {
        if (failure instanceof MqttConfigurationException || failure instanceof MqttConnectionException) {
            throw failure instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException(failure);
        }
        MqttException mqttException = failure instanceof MqttException existing
                ? existing
                : new MqttException("MQTT_INBOUND_ERROR",
                MqttExceptionCategory.SYSTEM,
                false,
                "MQTT 入站分发失败",
                failure,
                buildContext(envelope, failure));
        log.warn("MQTT入站处理失败: protocolId={}, topic={}, clientId={}, messageId={}, errorCode={}, category={}, message={}",
                mqttException.getContext().getOrDefault("protocolId", ""),
                envelope == null ? "" : envelope.topic(),
                envelope == null ? "" : envelope.clientId(),
                envelope == null ? 0 : envelope.messageId(),
                mqttException.getErrorCode(),
                mqttException.getCategory(),
                mqttException.getMessage(),
                mqttException);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new MqttInboundFailureEvent(this, envelope, mqttException));
        }
    }

    private Map<String, Object> buildContext(MqttInboundEnvelope envelope, Throwable failure) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (envelope != null) {
            context.put("topic", envelope.topic());
            context.put("clientId", envelope.clientId());
            context.put("messageId", envelope.messageId());
        }
        if (failure instanceof MqttException mqttException) {
            context.putAll(mqttException.getContext());
        }
        return context;
    }
}
