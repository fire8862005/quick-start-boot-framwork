package org.dw.mqtt.exception;

import java.util.Map;

/**
 * MQTT 连接异常。
 * <p>
 * 连接、断开连接以及底层回调阶段的失败都会优先归到这一类。
 */
public class MqttConnectionException extends MqttException {

    public MqttConnectionException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_CONNECTION_ERROR", MqttExceptionCategory.CONNECTION, true, message, cause, context);
    }
}
