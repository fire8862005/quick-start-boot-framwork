package org.dw.mqtt.exception;

import java.util.Map;

/**
 * 协议解码异常。
 * <p>
 * 表示原始 MQTT 报文已经收到了，但无法被当前业务协议正确解释。
 */
public class ProtocolDecodeException extends MqttException {

    public ProtocolDecodeException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PROTOCOL_DECODE_ERROR", MqttExceptionCategory.PROTOCOL, false, message, cause, context);
    }
}
