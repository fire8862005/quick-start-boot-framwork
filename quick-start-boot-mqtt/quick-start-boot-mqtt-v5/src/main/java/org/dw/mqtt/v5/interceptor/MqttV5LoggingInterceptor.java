package org.dw.mqtt.v5.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 入站日志拦截器。
 */
public class MqttV5LoggingInterceptor implements MqttV5InboundInterceptor {

    private static final Logger log = LoggerFactory.getLogger(MqttV5LoggingInterceptor.class);

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public MqttV5InboundEnvelope intercept(MqttV5InboundEnvelope envelope) {
        log.debug("MQTT V5 收到入站消息: topic={}, clientId={}, qos={}, retained={}", envelope.topic(), envelope.clientId(),
                envelope.qos(), envelope.retained());
        return envelope;
    }

}
