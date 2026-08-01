package org.dw.mqtt.v5.dispatch;

import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 入站失败处理器。
 */
public interface MqttV5InboundFailureHandler {

    void handle(MqttV5InboundEnvelope envelope, Throwable failure);

}
