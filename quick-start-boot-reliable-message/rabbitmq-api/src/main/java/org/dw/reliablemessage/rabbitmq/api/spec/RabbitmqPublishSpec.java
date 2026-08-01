package org.dw.reliablemessage.rabbitmq.api.spec;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;

/**
 * RabbitMQ 发布规格。
 *
 * @param <T> 业务载荷类型
 */
public final class RabbitmqPublishSpec<T> {

    private final String exchange;

    private final String routingKey;

    private final String type;

    private final String subtype;

    private final String messageKey;

    private final T payload;

    private final String sourceSystem;

    private final String businessDigest;

    private final Duration timeout;

    private final Map<String, String> headers;

    private RabbitmqPublishSpec(Builder<T> builder) {
        this.exchange = trim(builder.exchange);
        this.routingKey = trim(builder.routingKey);
        this.type = requireText(builder.type, "type must not be blank");
        this.subtype = builder.subtype == null || builder.subtype.isBlank() ? "DEFAULT" : builder.subtype.trim();
        this.messageKey = requireText(builder.messageKey, "messageKey must not be blank");
        this.payload = builder.payload;
        this.sourceSystem = trim(builder.sourceSystem);
        this.businessDigest = trim(builder.businessDigest);
        this.timeout = builder.timeout;
        this.headers = Map.copyOf(builder.headers);
        new RabbitmqDestination(exchange, routingKey, "", "").requireProducerDestination();
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
    }

    public String getExchange() {
        return exchange;
    }

    public String getRoutingKey() {
        return routingKey;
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

    public Map<String, String> getHeaders() {
        return headers;
    }

    public RabbitmqDestination destination() {
        return new RabbitmqDestination(exchange, routingKey, "", "");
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

        private String exchange;

        private String routingKey;

        private String type;

        private String subtype = "DEFAULT";

        private String messageKey;

        private T payload;

        private String sourceSystem;

        private String businessDigest;

        private Duration timeout;

        private final Map<String, String> headers = new LinkedHashMap<>();

        public Builder<T> exchange(String exchange) {
            this.exchange = exchange;
            return this;
        }

        public Builder<T> routingKey(String routingKey) {
            this.routingKey = routingKey;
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

        public Builder<T> header(String name, String value) {
            this.headers.put(requireText(name, "header name must not be blank"), Objects.requireNonNullElse(value, ""));
            return this;
        }

        public Builder<T> headers(Map<String, String> headers) {
            if (headers == null || headers.isEmpty()) {
                return this;
            }
            headers.forEach(this::header);
            return this;
        }

        public RabbitmqPublishSpec<T> build() {
            return new RabbitmqPublishSpec<>(this);
        }

    }

}
