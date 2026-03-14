package org.dw.mqtt.spring.integration.dispatch;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.springframework.context.ApplicationEvent;

/**
 * MQTT 入站失败事件。
 */
public class MqttInboundFailureEvent extends ApplicationEvent {

    private final MqttInboundEnvelope envelope;
    private final Throwable failure;

    public MqttInboundFailureEvent(Object source, MqttInboundEnvelope envelope, Throwable failure) {
        super(source);
        this.envelope = envelope;
        this.failure = failure;
    }

    public MqttInboundEnvelope getEnvelope() {
        return envelope;
    }

    public Throwable getFailure() {
        return failure;
    }
}
