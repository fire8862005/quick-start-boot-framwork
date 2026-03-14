package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * MQTT 配置异常。
 */
public class MqttConfigurationException extends MqttException {

    public MqttConfigurationException(String message) {
        this(message, null, Map.of());
    }

    public MqttConfigurationException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_CONFIGURATION_ERROR", MqttExceptionCategory.CONFIGURATION, false, message, cause, context);
    }
}
