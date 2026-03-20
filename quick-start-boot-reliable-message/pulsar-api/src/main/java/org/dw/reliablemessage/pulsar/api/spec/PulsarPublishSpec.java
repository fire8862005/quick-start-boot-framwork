package org.dw.reliablemessage.pulsar.api.spec;

import java.time.Duration;

/**
 * Pulsar 发布规格设计契约。
 *
 * @param <T> 业务载荷类型
 */
public final class PulsarPublishSpec<T> {

    private final String tenant;
    private final String namespace;
    private final String topic;
    private final String type;
    private final String subtype;
    private final String messageKey;
    private final T payload;
    private final String sourceSystem;
    private final Duration timeout;

    private PulsarPublishSpec(Builder<T> builder) {
        this.tenant = builder.tenant;
        this.namespace = builder.namespace;
        this.topic = builder.topic;
        this.type = builder.type;
        this.subtype = builder.subtype;
        this.messageKey = builder.messageKey;
        this.payload = builder.payload;
        this.sourceSystem = builder.sourceSystem;
        this.timeout = builder.timeout;
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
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

    public String getType() {
        return type;
    }

    public String getSubtype() {
        return subtype;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public T getPayload() {
        return payload;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public static final class Builder<T> {
        private String tenant;
        private String namespace;
        private String topic;
        private String type;
        private String subtype = "DEFAULT";
        private String messageKey;
        private T payload;
        private String sourceSystem;
        private Duration timeout;

        public Builder<T> tenant(String tenant) {
            this.tenant = tenant;
            return this;
        }

        public Builder<T> namespace(String namespace) {
            this.namespace = namespace;
            return this;
        }

        public Builder<T> topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder<T> type(String type) {
            this.type = type;
            return this;
        }

        public Builder<T> subtype(String subtype) {
            this.subtype = subtype;
            return this;
        }

        public Builder<T> messageKey(String messageKey) {
            this.messageKey = messageKey;
            return this;
        }

        public Builder<T> payload(T payload) {
            this.payload = payload;
            return this;
        }

        public Builder<T> sourceSystem(String sourceSystem) {
            this.sourceSystem = sourceSystem;
            return this;
        }

        public Builder<T> timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public PulsarPublishSpec<T> build() {
            return new PulsarPublishSpec<>(this);
        }
    }
}
