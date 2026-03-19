package org.dw.reliablemessage.api.listener;

import java.io.Serializable;
import java.time.Duration;
import java.util.Objects;

/**
 * 统一监听器定义。
 */
public final class ListenerDefinition implements Serializable {

    private final String id;
    private final ListenerMode mode;
    private final String beanName;
    private final String methodName;
    private final String topic;
    private final String group;
    private final int concurrency;
    private final Duration timeout;
    private final Class<?> payloadType;

    private ListenerDefinition(Builder builder) {
        this.id = builder.id;
        this.mode = Objects.requireNonNull(builder.mode, "mode must not be null");
        this.beanName = requireText(builder.beanName, "beanName must not be blank");
        this.methodName = builder.methodName;
        this.topic = requireText(builder.topic, "topic must not be blank");
        this.group = requireText(builder.group, "group must not be blank");
        this.concurrency = builder.concurrency <= 0 ? 1 : builder.concurrency;
        this.timeout = builder.timeout == null ? Duration.ofSeconds(25) : builder.timeout;
        this.payloadType = Objects.requireNonNull(builder.payloadType, "payloadType must not be null");
    }

    public static Builder builder(ListenerMode mode, String beanName, Class<?> payloadType) {
        return new Builder(mode, beanName, payloadType);
    }

    public static Builder forHandler(String beanName, Class<?> payloadType) {
        return new Builder(ListenerMode.HANDLER_BEAN, beanName, payloadType);
    }

    public static Builder forAnnotatedMethod(String beanName, String methodName, Class<?> payloadType) {
        return new Builder(ListenerMode.ANNOTATED_METHOD, beanName, payloadType).methodName(methodName);
    }

    public String getId() {
        return id;
    }

    public ListenerMode getMode() {
        return mode;
    }

    public String getBeanName() {
        return beanName;
    }

    public String getMethodName() {
        return methodName;
    }

    public String getTopic() {
        return topic;
    }

    public String getGroup() {
        return group;
    }

    public int getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public Class<?> getPayloadType() {
        return payloadType;
    }

    public String uniqueSubscriptionKey() {
        return topic + "::" + group;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    public static final class Builder {
        private String id;
        private final ListenerMode mode;
        private final String beanName;
        private String methodName;
        private String topic;
        private String group;
        private int concurrency = 1;
        private Duration timeout = Duration.ofSeconds(25);
        private final Class<?> payloadType;

        private Builder(ListenerMode mode, String beanName, Class<?> payloadType) {
            this.mode = mode;
            this.beanName = beanName;
            this.payloadType = payloadType;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder methodName(String methodName) {
            this.methodName = methodName;
            return this;
        }

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder group(String group) {
            this.group = group;
            return this;
        }

        public Builder concurrency(int concurrency) {
            this.concurrency = concurrency;
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public ListenerDefinition build() {
            return new ListenerDefinition(this);
        }
    }
}
