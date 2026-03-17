package org.dw.mqtt.interceptor;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认日志拦截器。
 * <p>
 * 放在最前面执行，只负责记录接收到的原始报文概要，不改写消息内容。
 */
public class LoggingInterceptor implements InboundInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LoggingInterceptor.class);

    @Override
    public int getOrder() {
        // 让它早于校验和限流执行，便于排查“为什么消息被后续拦截器拒绝”。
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
