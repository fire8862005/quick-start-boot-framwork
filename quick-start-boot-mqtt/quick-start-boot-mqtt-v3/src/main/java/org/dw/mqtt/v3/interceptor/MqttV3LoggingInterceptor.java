package org.dw.mqtt.v3.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 入站日志拦截器。
 */
public class MqttV3LoggingInterceptor implements MqttV3InboundInterceptor {

    private static final Logger log = LoggerFactory.getLogger(MqttV3LoggingInterceptor.class);

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public MqttV3InboundEnvelope intercept(MqttV3InboundEnvelope envelope) {
        log.debug("MQTT V3 收到入站消息: topic={}, clientId={}, qos={}, retained={}", envelope.topic(), envelope.clientId(),
                envelope.qos(), envelope.retained());
        return envelope;
    }

}
