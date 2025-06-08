package org.dw.mqtt.message;

import java.io.Serial;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import lombok.Builder;
import lombok.Data;

/**
 * MQTT 消息
 */
@Data
@Builder
public class MQTTMessage implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 消息主题
     */
    private String topic;

    /**
     * 消息内容
     */
    private byte[] payload;

    /**
     * QoS 级别 (0, 1, 2)
     */
    @Builder.Default
    private int qos = 1;

    /**
     * 是否保留消息
     */
    @Builder.Default
    private boolean retained = false;

    /**
     * 消息 ID
     */
    private int messageId;

    /**
     * 消息属性 (MQTT v5.0)
     */
    @Builder.Default
    private Map<String, Object> properties = new HashMap<>();

    /**
     * 创建文本消息
     */
    public static MQTTMessage textMessage(String topic, String content) {
        return MQTTMessage.builder()
                .topic(topic)
                .payload(content.getBytes(StandardCharsets.UTF_8))
                .build();
    }

    /**
     * 创建二进制消息
     */
    public static MQTTMessage binaryMessage(String topic, byte[] payload) {
        return MQTTMessage.builder()
                .topic(topic)
                .payload(payload)
                .build();
    }

    /**
     * 获取消息内容为字符串
     */
    public String getPayloadAsString() {
        return new String(this.payload, StandardCharsets.UTF_8);
    }

    /**
     * 设置消息内容为字符串
     */
    public void setPayloadAsString(String content) {
        this.payload = content.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 添加消息属性
     */
    public MQTTMessage addProperty(String key, Object value) {
        this.properties.put(key, value);
        return this;
    }

    /**
     * 获取消息属性
     */
    public Object getProperty(String key) {
        return this.properties.get(key);
    }

    /**
     * 设置 QoS 级别
     */
    public MQTTMessage qos(int qos) {
        this.qos = qos;
        return this;
    }

    /**
     * 设置是否保留消息
     */
    public MQTTMessage retained(boolean retained) {
        this.retained = retained;
        return this;
    }
} 