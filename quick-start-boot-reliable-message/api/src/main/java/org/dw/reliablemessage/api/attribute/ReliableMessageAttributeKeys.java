package org.dw.reliablemessage.api.attribute;

import quick.start.boot.core.attribute.AttributeKey;

/**
 * 可靠消息框架写入 MQ header/property 的协议属性键。
 * <p>
 * 这些 key 会跨 Kafka/Pulsar/RabbitMQ/RocketMQ 适配层传递，统一在 API 层定义可以避免
 * provider 实现各自硬编码同一批字符串，后续变更协议字段时也能集中评估兼容影响。
 */
public final class ReliableMessageAttributeKeys {

    public static final AttributeKey<String> TYPE = stringKey("x-reliable-message-type");

    public static final AttributeKey<String> SUBTYPE = stringKey("x-reliable-message-subtype");

    public static final AttributeKey<String> DIGEST = stringKey("x-reliable-message-digest");

    public static final AttributeKey<String> MESSAGE_ID = stringKey("x-reliable-message-message-id");

    public static final AttributeKey<String> MESSAGE_KEY = stringKey("x-reliable-message-message-key");

    public static final AttributeKey<String> ROCKETMQ_MESSAGE_ID = stringKey("x-rocketmq-message-id");

    private ReliableMessageAttributeKeys() {
    }

    private static AttributeKey<String> stringKey(String name) {
        return AttributeKey.valueOf(name, String.class);
    }
}
