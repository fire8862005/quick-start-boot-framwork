package org.dw.mqtt.spring.integration.exception;

/**
 * MQTT 异常分类。
 */
public enum MqttExceptionCategory {
    CONFIGURATION,
    CONNECTION,
    PUBLISH,
    SUBSCRIBE,
    PROTOCOL,
    BUSINESS,
    SYSTEM
}
