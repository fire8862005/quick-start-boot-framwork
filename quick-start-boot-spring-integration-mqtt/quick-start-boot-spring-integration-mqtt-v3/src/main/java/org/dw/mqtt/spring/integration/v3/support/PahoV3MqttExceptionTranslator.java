package org.dw.mqtt.spring.integration.v3.support;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.spring.integration.exception.MqttConnectionException;
import org.dw.mqtt.spring.integration.exception.MqttException;
import org.dw.mqtt.spring.integration.exception.MqttPublishException;
import org.dw.mqtt.spring.integration.exception.MqttSubscribeException;
import org.dw.mqtt.spring.integration.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.spring.integration.support.MqttOperation;

/**
 * Paho MQTT v3 异常翻译器。
 */
public class PahoV3MqttExceptionTranslator extends DefaultMqttExceptionTranslator {

    @Override
    public MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context) {
        if (throwable instanceof org.eclipse.paho.client.mqttv3.MqttException mqttException) {
            Map<String, Object> merged = new LinkedHashMap<>(context);
            merged.put("reasonCode", mqttException.getReasonCode());
            return switch (operation) {
                case CONNECT, DISCONNECT, CALLBACK -> new MqttConnectionException("Paho MQTT v3 连接处理失败", mqttException, merged);
                case PUBLISH -> new MqttPublishException("Paho MQTT v3 发布失败", mqttException, merged);
                case SUBSCRIBE, UNSUBSCRIBE -> new MqttSubscribeException("Paho MQTT v3 订阅失败", mqttException, merged);
            };
        }
        return super.translate(throwable, operation, context);
    }
}
