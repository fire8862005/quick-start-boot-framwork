package org.dw.reliablemessage.pulsar.api.spec;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * Pulsar 订阅规格。
 */
public final class PulsarSubscriptionSpec {

    private final String tenant;
    private final String namespace;
    private final String topic;
    private final String subscriptionName;
    private final PulsarSubscriptionType subscriptionType;
    private final Integer concurrency;
    private final Duration timeout;

    private PulsarSubscriptionSpec(Builder builder) {
        this.tenant = builder.tenant;
        this.namespace = builder.namespace;
        this.topic = builder.topic;
        this.subscriptionName = builder.subscriptionName;
        this.subscriptionType = builder.subscriptionType;
        this.concurrency = builder.concurrency;
        this.timeout = builder.timeout;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getTenant() {
        return tenant;
    }

    public String getNamespace() {
        return namespace;
    }

    public String getTopic() {
        return topic;
    }

    public String getSubscriptionName() {
        return subscriptionName;
    }

    public PulsarSubscriptionType getSubscriptionType() {
        return subscriptionType;
    }

    public Integer getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public String destinationTopic() {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic must not be blank");
        }
        if (topic.startsWith("persistent://") || topic.startsWith("non-persistent://")) {
            return topic.trim();
        }
        if (tenant == null || tenant.isBlank()) {
            throw new IllegalArgumentException("tenant must not be blank");
        }
        if (namespace == null || namespace.isBlank()) {
            throw new IllegalArgumentException("namespace must not be blank");
        }
        return "persistent://" + tenant.trim() + "/" + namespace.trim() + "/" + topic.trim();
    }

    /**
     * 转成当前框架内部使用的 ListenerDefinition。
     * <p>
     * Pulsar 下的 `subscription-name` 会映射到框架内部统一的 `group` 字段，
     * 这样可以复用现有监听器注册表和消费去重主键模型。
     *
     * @param beanName    处理器 Bean 名
     * @param payloadType 载荷类型
     * @return 监听器定义
     */
    public ListenerDefinition toListenerDefinition(String beanName, Class<?> payloadType) {
        ListenerDefinition.Builder builder = ListenerDefinition.forHandler(beanName, payloadType)
                .topic(destinationTopic())
                .group(requireText(subscriptionName, "subscriptionName must not be blank"))
                .subscriptionType((subscriptionType == null ? PulsarSubscriptionType.EXCLUSIVE : subscriptionType).name());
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
        private String tenant;
        private String namespace;
        private String topic;
        private String subscriptionName;
        private PulsarSubscriptionType subscriptionType = PulsarSubscriptionType.EXCLUSIVE;
        private Integer concurrency;
        private Duration timeout;

        public Builder tenant(String tenant) {
            this.tenant = tenant;
            return this;
        }

        public Builder namespace(String namespace) {
            this.namespace = namespace;
            return this;
        }

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder subscriptionName(String subscriptionName) {
            this.subscriptionName = subscriptionName;
            return this;
        }

        public Builder subscriptionType(PulsarSubscriptionType subscriptionType) {
            this.subscriptionType = subscriptionType;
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

        public PulsarSubscriptionSpec build() {
            return new PulsarSubscriptionSpec(this);
        }
    }
}
