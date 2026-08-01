package org.dw.mqtt.v3.dispatch;

import org.dw.mqtt.common.exception.MqttException;
import org.springframework.context.ApplicationEvent;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 入站失败事件。
 */
public class MqttV3InboundFailureEvent extends ApplicationEvent {

    private final MqttV3InboundEnvelope envelope;

    private final MqttException failure;

    public MqttV3InboundFailureEvent(Object source, MqttV3InboundEnvelope envelope, MqttException failure) {
        super(source);
        this.envelope = envelope;
        this.failure = failure;
    }

    public MqttV3InboundEnvelope getEnvelope() {
        return envelope;
    }

    public MqttException getFailure() {
        return failure;
    }

}
