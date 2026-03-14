package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * 协议解码异常。
 */
public class ProtocolDecodeException extends MqttException {

    public ProtocolDecodeException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PROTOCOL_DECODE_ERROR", MqttExceptionCategory.PROTOCOL, false, message, cause, context);
    }
}
