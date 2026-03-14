package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * 协议编码异常。
 */
public class ProtocolEncodeException extends MqttException {

    public ProtocolEncodeException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PROTOCOL_ENCODE_ERROR", MqttExceptionCategory.PROTOCOL, false, message, cause, context);
    }
}
