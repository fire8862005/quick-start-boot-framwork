package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * 业务处理异常。
 */
public class BusinessHandlerException extends MqttException {

    public BusinessHandlerException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_BUSINESS_HANDLER_ERROR", MqttExceptionCategory.BUSINESS, false, message, cause, context);
    }
}
