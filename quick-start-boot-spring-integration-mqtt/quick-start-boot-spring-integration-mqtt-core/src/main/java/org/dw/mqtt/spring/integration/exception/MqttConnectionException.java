package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * MQTT 连接异常。
 */
public class MqttConnectionException extends MqttException {

    public MqttConnectionException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_CONNECTION_ERROR", MqttExceptionCategory.CONNECTION, true, message, cause, context);
    }
}
