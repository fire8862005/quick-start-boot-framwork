package org.dw.mqtt.client;

import org.dw.mqtt.handler.MQTTPipeline;
import org.dw.mqtt.message.MQTTMessage;

/**
 * MQTT 客户端接口
 */
public interface MQTTClient {
    /**
     * 连接 MQTT 服务器
     *
     * @throws Exception 连接异常
     */
    void connect() throws Exception;

    /**
     * 断开连接
     *
     * @throws Exception 断开连接异常
     */
    void disconnect() throws Exception;

    /**
     * 发布消息
     *
     * @param message MQTT 消息
     * @throws Exception 发布异常
     */
    void publish(MQTTMessage message) throws Exception;

    /**
     * 发布消息
     *
     * @param topic   主题
     * @param payload 消息内容
     */
    void publish(String topic, byte[] payload) throws Exception;

    /**
     * 发布消息
     *
     * @param topic   主题
     * @param payload 消息内容
     * @param qos     服务质量
     */
    void publish(String topic, byte[] payload, int qos) throws Exception;

    /**
     * 发布消息
     *
     * @param topic   主题
     * @param payload 消息内容
     * @param qos     服务质量
     * @param retain  是否保留
     */
    void publish(String topic, byte[] payload, int qos, boolean retain);

    /**
     * 订阅主题
     *
     * @param topic 主题
     */
    void subscribe(String topic);
    /**
     * 订阅主题
     *
     * @param topic 主题
     * @param qos QoS 级别
     * @throws Exception 订阅异常
     */
    void subscribe(String topic, int qos);

    /**
     * 取消订阅
     *
     * @param topic 主题
     * @throws Exception 取消订阅异常
     */
    void unsubscribe(String topic) throws Exception;

    /**
     * 是否已连接
     *
     * @return 是否已连接
     */
    boolean isConnected();

    /**
     * 获取消息处理管道
     *
     * @return 消息处理管道
     */
    MQTTPipeline getPipeline();

    /**
     * 设置消息处理管道
     *
     * @param pipeline 消息处理管道
     */
    void setPipeline(MQTTPipeline pipeline);
} 