package org.dw.mqtt.common.exception;

import java.util.Map;

/**
 * 发布请求已提交给客户端，但等待确认超时，无法判断 Broker 是否已接收。
 */
public class MqttPublishOutcomeUnknownException extends MqttException {

    public MqttPublishOutcomeUnknownException(String message, Throwable cause, Map<String, Object> context) {
        super("MQTT_PUBLISH_OUTCOME_UNKNOWN", MqttExceptionCategory.PUBLISH, false, message, cause, context);
    }

}
