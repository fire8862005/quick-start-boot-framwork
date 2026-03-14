package org.dw.mqtt.spring.integration.support;

import java.util.Map;

import org.dw.mqtt.spring.integration.exception.MqttException;

/**
 * 底层客户端异常翻译器。
 */
public interface MqttExceptionTranslator {

    /**
     * 将底层异常翻译为框架统一异常。
     */
    MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context);
}
