package org.dw.mqtt.spring.integration.api.spi;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;

/**
 * 全局入站拦截器。
 */
public interface InboundInterceptor {

    /**
     * 当前拦截器执行顺序，值越小越早执行。
     */
    default int getOrder() {
        return 0;
    }

    /**
     * 判断当前报文是否需要执行该拦截器。
     */
    default boolean supports(MqttInboundEnvelope envelope) {
        return true;
    }

    /**
     * 拦截并返回新的入站报文。
     */
    MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) throws Exception;
}
