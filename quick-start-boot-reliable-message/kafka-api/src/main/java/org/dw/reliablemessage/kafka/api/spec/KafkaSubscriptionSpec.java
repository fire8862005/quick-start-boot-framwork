package org.dw.reliablemessage.kafka.api.spec;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * Kafka 订阅规格。
 */
public final class KafkaSubscriptionSpec {

    private final String topic;
    private final String group;
    private final String clientIdPrefix;
    private final Integer concurrency;
    private final Duration timeout;

    private KafkaSubscriptionSpec(Builder builder) {
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.group = requireText(builder.group, "group must not be blank");
        this.clientIdPrefix = builder.clientIdPrefix == null ? "" : builder.clientIdPrefix.trim();
        this.concurrency = builder.concurrency;
        this.timeout = builder.timeout;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getTopic() {
        return topic;
    }

    public String getGroup() {
        return group;
    }

    public String getClientIdPrefix() {
        return clientIdPrefix;
    }

    public Integer getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    /**
     * 转成当前框架内部仍然使用的 ListenerDefinition。
     *
     * @param beanName    处理器 Bean 名
     * @param payloadType 载荷类型
     * @return 监听器定义
     */
    public ListenerDefinition toListenerDefinition(String beanName, Class<?> payloadType) {
        ListenerDefinition.Builder builder = ListenerDefinition.forHandler(beanName, payloadType)
                .topic(topic)
                .group(group);
        if (!clientIdPrefix.isBlank()) {
            builder.clientIdPrefix(clientIdPrefix);
        }
        if (concurrency != null && concurrency > 0) {
            builder.concurrency(concurrency);
        }
        if (timeout != null) {
            builder.timeout(timeout);
        }
        return builder.build();
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    public static final class Builder {
        private String topic;
        private String group;
        private String clientIdPrefix;
        private Integer concurrency;
        private Duration timeout;

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder group(String group) {
            this.group = group;
            return this;
        }

        public Builder clientIdPrefix(String clientIdPrefix) {
            this.clientIdPrefix = clientIdPrefix;
            return this;
        }

        public Builder concurrency(Integer concurrency) {
            this.concurrency = concurrency;
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public KafkaSubscriptionSpec build() {
            return new KafkaSubscriptionSpec(this);
        }
    }
}
