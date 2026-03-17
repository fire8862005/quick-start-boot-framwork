package org.dw.mqtt.exception;

import java.util.Map;

/**
 * MQTT 订阅异常。
 * <p>
 * 订阅、退订以及底层订阅状态变更失败都统一收口到这一类。
 */
public class MqttSubscribeException extends MqttException {

    public MqttSubscribeException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_SUBSCRIBE_ERROR", MqttExceptionCategory.SUBSCRIBE, true, message, cause, context);
    }
}
