package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * MQTT 发布异常。
 */
public class MqttPublishException extends MqttException {

    public MqttPublishException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PUBLISH_ERROR", MqttExceptionCategory.PUBLISH, true, message, cause, context);
    }
}
