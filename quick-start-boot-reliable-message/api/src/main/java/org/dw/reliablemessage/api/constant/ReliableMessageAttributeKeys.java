package org.dw.reliablemessage.api.constant;

import quick.start.boot.core.attribute.AttributeKey;

/**
 * 可靠消息框架写入 MQ header/property 的协议属性键。
 * <p>
 * 这些 key 会跨 Kafka/Pulsar/RabbitMQ/RocketMQ 适配层传递，统一在 API 常量层定义可以避免 provider
 * 实现各自硬编码同一批字符串，后续变更协议字段时也能集中评估兼容影响。
 */
public final class ReliableMessageAttributeKeys {

    /**
     * 消息业务类型。
     */
    public static final AttributeKey<String> TYPE = stringKey("x-reliable-message-type");

    /**
     * 消息业务子类型。
     */
    public static final AttributeKey<String> SUBTYPE = stringKey("x-reliable-message-subtype");

    /**
     * 框架幂等摘要。
     */
    public static final AttributeKey<String> DIGEST = stringKey("x-reliable-message-digest");

    /**
     * 框架消息 id。
     */
    public static final AttributeKey<String> MESSAGE_ID = stringKey("x-reliable-message-message-id");

    /**
     * 业务消息 key。
     */
    public static final AttributeKey<String> MESSAGE_KEY = stringKey("x-reliable-message-message-key");

    /**
     * RocketMQ 原生消息 id，用于消费侧排障与日志关联。
     */
    public static final AttributeKey<String> ROCKETMQ_MESSAGE_ID = stringKey("x-rocketmq-message-id");

    private ReliableMessageAttributeKeys() {
    }

    private static AttributeKey<String> stringKey(String name) {
        return AttributeKey.valueOf(name, String.class);
    }

}
