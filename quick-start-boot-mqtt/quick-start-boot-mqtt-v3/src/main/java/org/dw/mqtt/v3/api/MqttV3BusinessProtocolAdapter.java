package org.dw.mqtt.v3.api;

import java.util.List;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;

/**
 * MQTT v3 业务协议适配器。
 */
public interface MqttV3BusinessProtocolAdapter<T> {

    String protocolId();

    default List<String> inboundTopicPatterns() {
        return List.of();
    }

    boolean supports(MqttV3InboundEnvelope envelope);

    T decode(MqttV3InboundEnvelope envelope);

    MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<T> request);

}
