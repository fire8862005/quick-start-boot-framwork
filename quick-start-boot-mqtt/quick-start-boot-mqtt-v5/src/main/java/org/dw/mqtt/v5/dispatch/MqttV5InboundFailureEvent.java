package org.dw.mqtt.v5.dispatch;

import org.dw.mqtt.common.exception.MqttException;
import org.springframework.context.ApplicationEvent;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 入站失败事件。
 */
public class MqttV5InboundFailureEvent extends ApplicationEvent {

    private final MqttV5InboundEnvelope envelope;

    private final MqttException failure;

    public MqttV5InboundFailureEvent(Object source, MqttV5InboundEnvelope envelope, MqttException failure) {
        super(source);
        this.envelope = envelope;
        this.failure = failure;
    }

    public MqttV5InboundEnvelope getEnvelope() {
        return envelope;
    }

    public MqttException getFailure() {
        return failure;
    }

}
