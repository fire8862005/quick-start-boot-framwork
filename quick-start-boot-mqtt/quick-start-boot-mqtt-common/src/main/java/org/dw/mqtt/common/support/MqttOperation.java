package org.dw.mqtt.common.support;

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
