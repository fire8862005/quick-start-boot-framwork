package org.dw.mqtt.support;

/**
 * MQTT 底层操作类型。
 * <p>
 * 主要用于异常翻译阶段，帮助把第三方客户端异常映射到更准确的统一异常类别。
 */
public enum MqttOperation {
    /**
     * 主动建立连接。
     */
    CONNECT,
    /**
     * 主动断开连接。
     */
    DISCONNECT,
    /**
     * 发布消息。
     */
    PUBLISH,
    /**
     * 发起订阅。
     */
    SUBSCRIBE,
    /**
     * 取消订阅。
     */
    UNSUBSCRIBE,
    /**
     * 底层客户端异步回调阶段。
     */
    CALLBACK
}
