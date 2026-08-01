package org.dw.mqtt.v5.api;

import java.util.List;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;

/**
 * MQTT v5 业务协议适配器。
 */
public interface MqttV5BusinessProtocolAdapter<T> {

    String protocolId();

    default List<String> inboundTopicPatterns() {
        return List.of();
    }

    boolean supports(MqttV5InboundEnvelope envelope);

    T decode(MqttV5InboundEnvelope envelope);

    MqttV5OutboundEnvelope encode(MqttV5ProtocolSendRequest<T> request);

}
