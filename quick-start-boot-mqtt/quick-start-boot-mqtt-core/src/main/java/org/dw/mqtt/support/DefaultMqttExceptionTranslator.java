package org.dw.mqtt.support;

import java.util.Map;

import org.dw.mqtt.exception.MqttConnectionException;
import org.dw.mqtt.exception.MqttException;
import org.dw.mqtt.exception.MqttPublishException;
import org.dw.mqtt.exception.MqttSubscribeException;

/**
 * 默认异常翻译器。
 * <p>
 * 当具体 transport 没有提供更细粒度翻译时，按操作类型把底层异常归并到统一的连接、
 * 发布、订阅异常模型里，保证上层处理逻辑不直接依赖第三方客户端异常类型。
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
