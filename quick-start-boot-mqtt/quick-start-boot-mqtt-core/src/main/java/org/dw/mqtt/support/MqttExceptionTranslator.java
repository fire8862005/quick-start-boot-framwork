package org.dw.mqtt.support;

import java.util.Map;

import org.dw.mqtt.exception.MqttException;

/**
 * 底层客户端异常翻译器。
 * <p>
 * 不同 transport 可以在这里补充自己的 reasonCode、returnCode 等上下文，
 * 但最终都应翻译成框架统一的 {@link MqttException} 体系。
 */
public interface MqttExceptionTranslator {

    /**
     * 将底层异常翻译为框架统一异常。
     */
    MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context);
}
