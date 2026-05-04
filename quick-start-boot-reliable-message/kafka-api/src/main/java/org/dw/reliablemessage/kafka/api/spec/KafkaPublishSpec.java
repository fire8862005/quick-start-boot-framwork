package org.dw.reliablemessage.kafka.api.spec;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;

/**
 * Kafka 发布规格。
 *
 * @param <T> 业务载荷类型
 */
public final class KafkaPublishSpec<T> {

    private final String topic;
    private final String type;
    private final String subtype;
    private final String messageKey;
    private final T payload;
    private final String sourceSystem;
    private final String businessDigest;
    private final Integer partition;
    private final Duration timeout;
    private final Map<String, String> headers;

    private KafkaPublishSpec(Builder<T> builder) {
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.type = requireText(builder.type, "type must not be blank");
        this.subtype = builder.subtype == null || builder.subtype.isBlank() ? "DEFAULT" : builder.subtype.trim();
        this.messageKey = requireText(builder.messageKey, "messageKey must not be blank");
        this.payload = builder.payload;
        this.sourceSystem = builder.sourceSystem == null ? "" : builder.sourceSystem.trim();
        this.businessDigest = builder.businessDigest == null ? "" : builder.businessDigest.trim();
        this.partition = requirePartition(builder.partition);
        this.timeout = builder.timeout;
        this.headers = Map.copyOf(builder.headers);
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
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

    public Integer getPartition() {
        return partition;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    /**
     * 转成当前可靠消息框架内部仍然使用的统一消息对象。
     *
     * @return 统一可靠消息
     */
    public ReliableMessage<T> toReliableMessage() {
        ReliableMessage<T> message = ReliableMessage.of(topic, type, subtype, messageKey, payload);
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

    private static Integer requirePartition(Integer partition) {
        if (partition != null && partition < 0) {
            throw new IllegalArgumentException("partition must be greater than or equal to 0");
        }
        return partition;
    }

    public static final class Builder<T> {
        private String topic;
        private String type;
        private String subtype = "DEFAULT";
        private String messageKey;
        private T payload;
        private String sourceSystem;
        private String businessDigest;
        private Integer partition;
        private Duration timeout;
        private final Map<String, String> headers = new LinkedHashMap<>();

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
         *
         * @param businessDigest 业务语义指纹
         * @return builder
         */
        public Builder<T> businessDigest(String businessDigest) {
            this.businessDigest = businessDigest;
            return this;
        }

        public Builder<T> partition(Integer partition) {
            this.partition = partition;
            return this;
        }

        public Builder<T> timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public Builder<T> header(String name, String value) {
            this.headers.put(requireText(name, "header name must not be blank"), Objects.requireNonNullElse(value, ""));
            return this;
        }

        /**
         * 批量声明单条消息的 Kafka header。
         * <p>
         * 这属于 provider expert API 范畴，仍然会走框架主链路。
         *
         * @param headers header 集合
         * @return builder
         */
        public Builder<T> headers(Map<String, String> headers) {
            if (headers == null || headers.isEmpty()) {
                return this;
            }
            headers.forEach(this::header);
            return this;
        }

        public KafkaPublishSpec<T> build() {
            return new KafkaPublishSpec<>(this);
        }
    }
}
