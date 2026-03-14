package org.dw.mqtt.spring.integration.api.model;

/**
 * MQTT 订阅规格。
 *
 * @param topic 订阅主题
 * @param qos   QoS 级别
 */
public record SubscriptionSpec(String topic, int qos) {

    public SubscriptionSpec {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("订阅主题不能为空");
        }
        if (qos < 0 || qos > 2) {
            throw new IllegalArgumentException("QoS 级别必须在 0 到 2 之间");
        }
    }

    /**
     * 使用默认 QoS 1 创建订阅规格。
     */
    public static SubscriptionSpec of(String topic) {
        return new SubscriptionSpec(topic, 1);
    }
}
