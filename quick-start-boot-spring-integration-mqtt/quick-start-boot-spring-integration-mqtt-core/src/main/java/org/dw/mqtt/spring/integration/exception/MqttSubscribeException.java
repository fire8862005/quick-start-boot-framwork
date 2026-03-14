package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * MQTT 订阅异常。
 */
public class MqttSubscribeException extends MqttException {

    public MqttSubscribeException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_SUBSCRIBE_ERROR", MqttExceptionCategory.SUBSCRIBE, true, message, cause, context);
    }
}
