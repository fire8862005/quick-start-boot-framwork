package org.dw.reliablemessage.rocketmq.api.spec;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;

/**
 * RocketMQ 发布规格。
 *
 * @param <T> 业务载荷类型
 */
public final class RocketmqPublishSpec<T> {

    private final String topic;

    private final String tag;

    private final String messageGroup;

    private final String type;

    private final String subtype;

    private final String messageKey;

    private final T payload;

    private final String sourceSystem;

    private final String businessDigest;

    private final Duration timeout;

    private final Map<String, String> properties;

    private RocketmqPublishSpec(Builder<T> builder) {
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.tag = trim(builder.tag);
        this.messageGroup = trim(builder.messageGroup);
        this.type = requireText(builder.type, "type must not be blank");
        this.subtype = builder.subtype == null || builder.subtype.isBlank() ? "DEFAULT" : builder.subtype.trim();
        this.messageKey = requireText(builder.messageKey, "messageKey must not be blank");
        this.payload = builder.payload;
        this.sourceSystem = trim(builder.sourceSystem);
        this.businessDigest = trim(builder.businessDigest);
        this.timeout = builder.timeout;
        this.properties = Map.copyOf(builder.properties);
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
    }

    public String getTopic() {
        return topic;
    }

    public String getTag() {
        return tag;
    }

    public String getMessageGroup() {
        return messageGroup;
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

    public RocketmqDestination destination() {
        return new RocketmqDestination(topic, tag, messageGroup);
    }

    public ReliableMessage<T> toReliableMessage() {
        ReliableMessage<T> message = ReliableMessage.of(destination().toTopic(), type, subtype, messageKey, payload);
        if (!businessDigest.isBlank()) {
            message.setBusinessDigest(businessDigest);
        }
        if (!sourceSystem.isBlank()) {
            message.setHeader(new ReliableMessageHeader(null, null, sourceSystem, null, Instant.now()));
        }
        return message;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public static final class Builder<T> {

        private String topic;

        private String tag;

        private String messageGroup;

        private String type;

        private String subtype = "DEFAULT";

        private String messageKey;

        private T payload;

        private String sourceSystem;

        private String businessDigest;

        private Duration timeout;

        private final Map<String, String> properties = new LinkedHashMap<>();

        public Builder<T> topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder<T> tag(String tag) {
            this.tag = tag;
            return this;
        }

        public Builder<T> messageGroup(String messageGroup) {
            this.messageGroup = messageGroup;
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

        public RocketmqPublishSpec<T> build() {
            return new RocketmqPublishSpec<>(this);
        }

    }

}
