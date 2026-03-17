package org.dw.mqtt.transport.paho.v5.support;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.exception.MqttConnectionException;
import org.dw.mqtt.exception.MqttException;
import org.dw.mqtt.exception.MqttPublishException;
import org.dw.mqtt.exception.MqttSubscribeException;
import org.dw.mqtt.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.support.MqttOperation;

/**
 * Paho MQTT v5 异常翻译器。
 * <p>
 * 在统一异常模型里补充 v5 特有的 reasonCode，方便区分连接、发布和订阅阶段的失败细节。
 */
public class PahoV5MqttExceptionTranslator extends DefaultMqttExceptionTranslator {

    @Override
    public MqttException translate(Throwable throwable, MqttOperation operation, Map<String, Object> context) {
        if (throwable instanceof org.eclipse.paho.mqttv5.common.MqttException mqttException) {
            Map<String, Object> merged = new LinkedHashMap<>(context);
            merged.put("reasonCode", mqttException.getReasonCode());
            return switch (operation) {
                case CONNECT, DISCONNECT, CALLBACK -> new MqttConnectionException("Paho MQTT v5 连接处理失败", mqttException, merged);
                case PUBLISH -> new MqttPublishException("Paho MQTT v5 发布失败", mqttException, merged);
                case SUBSCRIBE, UNSUBSCRIBE -> new MqttSubscribeException("Paho MQTT v5 订阅失败", mqttException, merged);
            };
        }
        return super.translate(throwable, operation, context);
    }
}
