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
    private final String subscription;
    private final String topic;
    private final String group;
    private final String clientIdPrefix;
    private final String subscriptionType;
    private final int concurrency;
    private final Duration timeout;
    private final ConsumerFailurePolicy failurePolicy;
    private final ConsumerRetryOptions retryOptions;
    private final boolean retryConfigured;
    private final Class<?> payloadType;

    private ListenerDefinition(Builder builder) {
        this.id = builder.id;
        this.mode = Objects.requireNonNull(builder.mode, "mode must not be null");
        this.beanName = requireText(builder.beanName, "beanName must not be blank");
        this.methodName = builder.methodName;
        this.subscription = trimToEmpty(builder.subscription);
        this.topic = trimToEmpty(builder.topic);
        this.group = trimToEmpty(builder.group);
        this.clientIdPrefix = trimToEmpty(builder.clientIdPrefix);
        this.subscriptionType = trimToEmpty(builder.subscriptionType);
        this.concurrency = builder.concurrency;
        this.timeout = builder.timeout;
        this.failurePolicy = builder.failurePolicy;
        this.retryOptions = builder.retryOptions == null ? ConsumerRetryOptions.defaults() : builder.retryOptions;
        this.retryConfigured = builder.retryConfigured;
        this.payloadType = Objects.requireNonNull(builder.payloadType, "payloadType must not be null");
        if (this.subscription.isBlank() && this.topic.isBlank()) {
            throw new IllegalArgumentException("topic or subscription must not be blank");
        }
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

    public String getSubscription() {
        return subscription;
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

    public String getSubscriptionType() {
        return subscriptionType;
    }

    public int getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public ConsumerFailurePolicy getFailurePolicy() {
        return failurePolicy;
    }

    public ConsumerRetryOptions getRetryOptions() {
        return retryOptions;
    }

    public boolean isRetryConfigured() {
        return retryConfigured;
    }

    public Class<?> getPayloadType() {
        return payloadType;
    }

    public String uniqueSubscriptionKey() {
        return topic + "::" + group;
    }

    @Override
    public String toString() {
        return "ListenerDefinition{" +
                "id='" + id + '\'' +
                ", mode=" + mode +
                ", beanName='" + beanName + '\'' +
                ", methodName='" + methodName + '\'' +
                ", subscription='" + subscription + '\'' +
                ", topic='" + topic + '\'' +
                ", group='" + group + '\'' +
                ", clientIdPrefix='" + clientIdPrefix + '\'' +
                ", subscriptionType='" + subscriptionType + '\'' +
                ", concurrency=" + concurrency +
                ", timeout=" + timeout +
                ", failurePolicy=" + failurePolicy +
                ", retryOptions=" + retryOptions +
                ", retryConfigured=" + retryConfigured +
                ", payloadType=" + payloadType +
                '}';
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, mode, beanName, methodName, subscription, topic, group, clientIdPrefix,
                subscriptionType, concurrency, timeout, failurePolicy, retryOptions, retryConfigured, payloadType);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ListenerDefinition other)) {
            return false;
        }
        return Objects.equals(id, other.id)
                && mode == other.mode
                && Objects.equals(beanName, other.beanName)
                && Objects.equals(methodName, other.methodName)
                && Objects.equals(subscription, other.subscription)
                && Objects.equals(topic, other.topic)
                && Objects.equals(group, other.group)
                && Objects.equals(clientIdPrefix, other.clientIdPrefix)
                && Objects.equals(subscriptionType, other.subscriptionType)
                && concurrency == other.concurrency
                && Objects.equals(timeout, other.timeout)
                && failurePolicy == other.failurePolicy
                && Objects.equals(retryOptions, other.retryOptions)
                && retryConfigured == other.retryConfigured
                && Objects.equals(payloadType, other.payloadType);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    public static final class Builder {
        private String id;
        private final ListenerMode mode;
        private final String beanName;
        private String methodName;
        private String subscription;
        private String topic;
        private String group;
        private String clientIdPrefix;
        private String subscriptionType;
        private int concurrency;
        private Duration timeout;
        private ConsumerFailurePolicy failurePolicy;
        private ConsumerRetryOptions retryOptions;
        private boolean retryConfigured;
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

        public Builder subscription(String subscription) {
            this.subscription = subscription;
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

        public Builder clientIdPrefix(String clientIdPrefix) {
            this.clientIdPrefix = clientIdPrefix;
            return this;
        }

        public Builder subscriptionType(String subscriptionType) {
            this.subscriptionType = subscriptionType;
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

        public Builder failurePolicy(ConsumerFailurePolicy failurePolicy) {
            this.failurePolicy = failurePolicy;
            return this;
        }

        public Builder retryOptions(ConsumerRetryOptions retryOptions) {
            this.retryOptions = retryOptions;
            return this;
        }

        public Builder retryConfigured(boolean retryConfigured) {
            this.retryConfigured = retryConfigured;
            return this;
        }

        public ListenerDefinition build() {
            return new ListenerDefinition(this);
        }
    }
}
