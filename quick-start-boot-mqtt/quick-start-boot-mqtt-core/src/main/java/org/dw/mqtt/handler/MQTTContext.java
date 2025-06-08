package org.dw.mqtt.handler;

import java.util.HashMap;
import java.util.Map;

import org.dw.mqtt.message.MQTTMessage;

/**
 * MQTT 消息处理上下文
 */
public class MQTTContext {

    private final Map<String, Object> attributes = new HashMap<>();
    private final MQTTPipeline pipeline;
    private MQTTHandler next;

    public MQTTContext(MQTTPipeline pipeline) {
        this.pipeline = pipeline;
    }

    /**
     * 设置属性
     *
     * @param key 属性键
     * @param value 属性值
     */
    public void setAttribute(String key, Object value) {
        attributes.put(key, value);
    }

    /**
     * 获取属性
     *
     * @param key 属性键
     * @return 属性值
     */
    public Object getAttribute(String key) {
        return attributes.get(key);
    }

    /**
     * 移除属性
     *
     * @param key 属性键
     */
    public void removeAttribute(String key) {
        attributes.remove(key);
    }

    /**
     * 获取下一个处理器
     *
     * @return 下一个处理器
     */
    public MQTTHandler getNext() {
        return next;
    }

    /**
     * 设置下一个处理器
     *
     * @param next 下一个处理器
     */
    public void setNext(MQTTHandler next) {
        this.next = next;
    }

    /**
     * 获取处理管道
     *
     * @return 处理管道
     */
    public MQTTPipeline getPipeline() {
        return pipeline;
    }

    /**
     * 继续处理
     *
     * @param message MQTT 消息
     * @throws Exception 处理异常
     */
    public void fireNext(MQTTMessage message) throws Exception {
        if (next != null) {
            next.handle(message, this);
        }
    }
}