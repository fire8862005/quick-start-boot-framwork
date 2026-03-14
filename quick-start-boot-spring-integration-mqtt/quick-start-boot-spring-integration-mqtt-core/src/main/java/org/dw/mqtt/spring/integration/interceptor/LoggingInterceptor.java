package org.dw.mqtt.spring.integration.interceptor;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.spi.InboundInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认日志拦截器。
 */
public class LoggingInterceptor implements InboundInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LoggingInterceptor.class);

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        log.debug("收到MQTT消息: clientId={}, topic={}, qos={}, retained={}, payloadSize={}",
                envelope.clientId(),
                envelope.topic(),
                envelope.qos(),
                envelope.retained(),
                envelope.payload().length);
        return envelope;
    }
}
