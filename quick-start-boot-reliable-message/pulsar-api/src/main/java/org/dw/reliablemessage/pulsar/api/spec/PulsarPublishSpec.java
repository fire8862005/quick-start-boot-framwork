package org.dw.reliablemessage.pulsar.api.spec;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;

/**
 * Pulsar 发布规格。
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

    private final String businessDigest;

    private final Duration timeout;

    private final Map<String, String> properties;

    private PulsarPublishSpec(Builder<T> builder) {
        this.tenant = trimToEmpty(builder.tenant);
        this.namespace = trimToEmpty(builder.namespace);
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.type = requireText(builder.type, "type must not be blank");
        this.subtype = builder.subtype == null || builder.subtype.isBlank() ? "DEFAULT" : builder.subtype.trim();
        this.messageKey = requireText(builder.messageKey, "messageKey must not be blank");
        this.payload = builder.payload;
        this.sourceSystem = trimToEmpty(builder.sourceSystem);
        this.businessDigest = trimToEmpty(builder.businessDigest);
        this.timeout = builder.timeout;
        this.properties = Map.copyOf(builder.properties);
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

    public String getBusinessDigest() {
        return businessDigest;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public Map<String, String> getProperties() {
        return properties;
    }

    /**
     * 转成当前可靠消息框架内部使用的统一消息对象。
     * @return 统一可靠消息
     */
    public ReliableMessage<T> toReliableMessage() {
        ReliableMessage<T> message = ReliableMessage.of(destinationTopic(), type, subtype, messageKey, payload);
        if (!businessDigest.isBlank()) {
            message.setBusinessDigest(businessDigest);
        }
        if (!sourceSystem.isBlank()) {
            message.setHeader(new ReliableMessageHeader(null, null, sourceSystem, null, Instant.now()));
        }
        return message;
    }

    public String destinationTopic() {
        if (topic.startsWith("persistent://") || topic.startsWith("non-persistent://")) {
            return topic;
        }
        return "persistent://" + requireText(tenant, "tenant must not be blank") + "/"
                + requireText(namespace, "namespace must not be blank") + "/" + topic;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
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

        private String businessDigest;

        private Duration timeout;

        private final Map<String, String> properties = new LinkedHashMap<>();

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

        /**
         * 声明稳定业务语义指纹，避免 expert API 重试时退回到 messageId / createdAt 兜底指纹。
         * @param businessDigest 业务语义指纹
         * @return builder
         */
        public Builder<T> businessDigest(String businessDigest) {
            this.businessDigest = businessDigest;
            return this;
        }

        public Builder<T> timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public Builder<T> property(String name, String value) {
            this.properties.put(requireText(name, "property name must not be blank"),
                    Objects.requireNonNullElse(value, ""));
            return this;
        }

        public Builder<T> properties(Map<String, String> properties) {
            if (properties == null || properties.isEmpty()) {
                return this;
            }
            properties.forEach(this::property);
            return this;
        }

        public PulsarPublishSpec<T> build() {
            return new PulsarPublishSpec<>(this);
        }

    }

}
