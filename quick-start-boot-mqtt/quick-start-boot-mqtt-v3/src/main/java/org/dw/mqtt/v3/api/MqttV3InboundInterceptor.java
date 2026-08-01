package org.dw.mqtt.v3.api;

import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT v3 入站拦截器。
 */
public interface MqttV3InboundInterceptor {

    default int getOrder() {
        return 0;
    }

    default boolean supports(MqttV3InboundEnvelope envelope) {
        return true;
    }

    MqttV3InboundEnvelope intercept(MqttV3InboundEnvelope envelope) throws Exception;

}
