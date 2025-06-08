package org.dw.mqtt.handler;

import org.dw.mqtt.message.MQTTMessage;

/**
 * MQTT 消息处理器接口
 */
public interface MQTTHandler {

    /**
     * 处理消息
     *
     * @param message MQTT 消息
     * @param ctx 处理上下文
     * @throws Exception 处理异常
     */
    void handle(MQTTMessage message, MQTTContext ctx) throws Exception;

    /**
     * 获取处理器名称
     *
     * @return 处理器名称
     */
    String getName();
}