package org.dw.mqtt.common.support;

import java.util.Map;

import org.dw.mqtt.common.exception.MqttException;

/**
 * 底层客户端异常翻译器。
 */
public interface MqttExceptionTranslator {

    /**
     * 将第三方客户端异常翻译为框架统一异常。
     */
    MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context);

}
