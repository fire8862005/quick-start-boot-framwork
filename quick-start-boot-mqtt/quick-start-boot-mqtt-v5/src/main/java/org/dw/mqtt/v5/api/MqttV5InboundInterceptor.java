package org.dw.mqtt.v5.api;

import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT v5 入站拦截器。
 */
public interface MqttV5InboundInterceptor {

    default int getOrder() {
        return 0;
    }

    default boolean supports(MqttV5InboundEnvelope envelope) {
        return true;
    }

    MqttV5InboundEnvelope intercept(MqttV5InboundEnvelope envelope) throws Exception;

}
