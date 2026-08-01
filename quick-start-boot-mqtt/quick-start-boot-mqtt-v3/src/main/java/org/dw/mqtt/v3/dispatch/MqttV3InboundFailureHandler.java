package org.dw.mqtt.v3.dispatch;

import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 入站失败处理器。
 */
public interface MqttV3InboundFailureHandler {

    void handle(MqttV3InboundEnvelope envelope, Throwable failure);

}
