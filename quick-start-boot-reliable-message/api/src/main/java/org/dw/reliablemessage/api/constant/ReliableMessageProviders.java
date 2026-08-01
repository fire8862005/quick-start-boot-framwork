package org.dw.reliablemessage.api.constant;

/**
 * 可靠消息 provider 名称常量。
 * <p>
 * 这些值用于 provider SPI 身份、日志和观测字段，表示 provider 名称本身； 它们不是 MQ header/property 的属性键，因此不要使用
 * {@link ReliableMessageAttributeKeys} 表达。
 */
public final class ReliableMessageProviders {

    public static final String KAFKA = "kafka";

    public static final String PULSAR = "pulsar";

    public static final String RABBITMQ = "rabbitmq";

    public static final String ROCKETMQ = "rocketmq";

    private ReliableMessageProviders() {
    }

}
