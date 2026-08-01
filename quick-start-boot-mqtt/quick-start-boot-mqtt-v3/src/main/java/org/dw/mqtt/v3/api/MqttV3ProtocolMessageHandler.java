package org.dw.mqtt.v3.api;

import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT v3 业务消息处理器。
 */
public interface MqttV3ProtocolMessageHandler<T> {

    Class<T> payloadType();

    void handle(T payload, MqttV3InboundEnvelope envelope) throws Exception;

}
