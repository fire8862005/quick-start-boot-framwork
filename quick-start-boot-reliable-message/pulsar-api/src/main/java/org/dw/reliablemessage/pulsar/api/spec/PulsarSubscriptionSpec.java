package org.dw.reliablemessage.pulsar.api.spec;

import java.time.Duration;

/**
 * Pulsar 订阅规格设计契约。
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
