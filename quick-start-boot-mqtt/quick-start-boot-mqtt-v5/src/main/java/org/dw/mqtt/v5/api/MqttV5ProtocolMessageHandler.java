package org.dw.mqtt.v5.api;

import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT v5 业务消息处理器。
 */
public interface MqttV5ProtocolMessageHandler<T> {

    Class<T> payloadType();

    void handle(T payload, MqttV5InboundEnvelope envelope) throws Exception;

}
