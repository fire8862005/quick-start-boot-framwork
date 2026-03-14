package org.dw.mqtt.spring.integration.support;

/**
 * MQTT 底层操作类型。
 */
public enum MqttOperation {
    CONNECT,
    DISCONNECT,
    PUBLISH,
    SUBSCRIBE,
    UNSUBSCRIBE,
    CALLBACK
}
