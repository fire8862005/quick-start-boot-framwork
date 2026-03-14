package org.dw.mqtt.spring.integration.exception;

import java.util.Map;

/**
 * 协议路由未命中异常。
 */
public class ProtocolRouteNotFoundException extends MqttException {

    public ProtocolRouteNotFoundException(String message, Map<String, Object> context) {
        super("MQTT_PROTOCOL_ROUTE_NOT_FOUND", MqttExceptionCategory.PROTOCOL, false, message, null, context);
    }
}
