package org.dw.mqtt.v5.dispatch;

import java.util.LinkedHashMap;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 默认入站失败处理器。
 */
public class MqttV5DefaultInboundFailureHandler implements MqttV5InboundFailureHandler {
    private static final Logger log = LoggerFactory.getLogger(MqttV5DefaultInboundFailureHandler.class);
    private final ApplicationEventPublisher eventPublisher;

    public MqttV5DefaultInboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void handle(MqttV5InboundEnvelope envelope, Throwable failure) {
        if (failure instanceof MqttConfigurationException || failure instanceof MqttConnectionException) {
            throw failure instanceof RuntimeException runtimeException ? runtimeException : new IllegalStateException(failure);
        }
        MqttException mqttException = failure instanceof MqttException existing
                ? existing
                : new MqttException("MQTT_V5_INBOUND_ERROR", MqttExceptionCategory.SYSTEM, false, "MQTT V5 入站分发失败", failure, buildContext(envelope));
        log.warn("MQTT V5 入站处理失败: topic={}, clientId={}, errorCode={}, message={}",
                envelope == null ? "" : envelope.topic(),
                envelope == null ? "" : envelope.clientId(),
                mqttException.getErrorCode(),
                mqttException.getMessage(),
                mqttException);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new MqttV5InboundFailureEvent(this, envelope, mqttException));
        }
    }

    private Map<String, Object> buildContext(MqttV5InboundEnvelope envelope) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (envelope != null) {
            context.put("topic", envelope.topic());
            context.put("clientId", envelope.clientId());
            context.put("messageId", envelope.messageId());
        }
        return context;
    }
}
