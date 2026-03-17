package org.dw.mqtt.exception;

import java.util.Map;

/**
 * MQTT 发布异常。
 * <p>
 * 用于标识“业务对象已经编码完成，但原始报文发送失败”的场景。
 */
public class MqttPublishException extends MqttException {

    public MqttPublishException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PUBLISH_ERROR", MqttExceptionCategory.PUBLISH, true, message, cause, context);
    }
}
