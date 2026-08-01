package org.dw.reliablemessage.rocketmq.api.spec;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * RocketMQ 订阅规格。
 */
public final class RocketmqSubscriptionSpec {

    private final String topic;

    private final String tag;

    private final String consumerGroup;

    private final String messageGroup;

    private final Integer concurrency;

    private final Duration timeout;

    private RocketmqSubscriptionSpec(Builder builder) {
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.tag = trim(builder.tag);
        this.consumerGroup = requireText(builder.consumerGroup, "consumerGroup must not be blank");
        this.messageGroup = trim(builder.messageGroup);
        this.concurrency = builder.concurrency;
        this.timeout = builder.timeout;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getTopic() {
        return topic;
    }

    public String getTag() {
        return tag;
    }

    public String getConsumerGroup() {
        return consumerGroup;
    }

    public String getMessageGroup() {
        return messageGroup;
    }

    public Integer getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public RocketmqDestination destination() {
        return new RocketmqDestination(topic, tag, messageGroup);
    }

    public ListenerDefinition toListenerDefinition(String beanName, Class<?> payloadType) {
        ListenerDefinition.Builder builder = ListenerDefinition.forHandler(beanName, payloadType)
            .topic(destination().toTopic())
            .group(consumerGroup);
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

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public static final class Builder {

        private String topic;

        private String tag;

        private String consumerGroup;

        private String messageGroup;

        private Integer concurrency;

        private Duration timeout;

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder tag(String tag) {
            this.tag = tag;
            return this;
        }

        public Builder consumerGroup(String consumerGroup) {
            this.consumerGroup = consumerGroup;
            return this;
        }

        public Builder messageGroup(String messageGroup) {
            this.messageGroup = messageGroup;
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

        public RocketmqSubscriptionSpec build() {
            return new RocketmqSubscriptionSpec(this);
        }

    }

}
