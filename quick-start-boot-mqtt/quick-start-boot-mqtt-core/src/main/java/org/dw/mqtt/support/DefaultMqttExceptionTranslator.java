package org.dw.mqtt.support;

import java.util.Map;

import org.dw.mqtt.exception.MqttConnectionException;
import org.dw.mqtt.exception.MqttException;
import org.dw.mqtt.exception.MqttPublishException;
import org.dw.mqtt.exception.MqttSubscribeException;

/**
 * 默认异常翻译器。
 */
public class DefaultMqttExceptionTranslator implements MqttExceptionTranslator {

    @Override
    public MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context) {
        if (throwable instanceof MqttException mqttException) {
            return mqttException;
        }
        return switch (operation) {
            case CONNECT, DISCONNECT -> new MqttConnectionException("MQTT 连接操作失败", throwable, context);
            case PUBLISH -> new MqttPublishException("MQTT 发布失败", throwable, context);
            case SUBSCRIBE, UNSUBSCRIBE -> new MqttSubscribeException("MQTT 订阅操作失败", throwable, context);
            case CALLBACK -> new MqttConnectionException("MQTT 回调处理失败", throwable, context);
        };
    }
}
