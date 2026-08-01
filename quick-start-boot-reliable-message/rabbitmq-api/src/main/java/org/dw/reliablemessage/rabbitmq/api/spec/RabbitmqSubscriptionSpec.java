package org.dw.reliablemessage.rabbitmq.api.spec;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * RabbitMQ 订阅规格。
 */
public final class RabbitmqSubscriptionSpec {

    private final String exchange;

    private final String queue;

    private final String bindingKey;

    private final Integer concurrency;

    private final Duration timeout;

    private RabbitmqSubscriptionSpec(Builder builder) {
        this.exchange = trim(builder.exchange);
        this.queue = requireText(builder.queue, "queue must not be blank");
        this.bindingKey = trim(builder.bindingKey);
        this.concurrency = builder.concurrency;
        this.timeout = builder.timeout;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getExchange() {
        return exchange;
    }

    public String getQueue() {
        return queue;
    }

    public String getBindingKey() {
        return bindingKey;
    }

    public Integer getConcurrency() {
        return concurrency;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public RabbitmqDestination destination() {
        return new RabbitmqDestination(exchange, "", queue, bindingKey);
    }

    public ListenerDefinition toListenerDefinition(String beanName, Class<?> payloadType) {
        ListenerDefinition.Builder builder = ListenerDefinition.forHandler(beanName, payloadType)
            .topic(destination().toTopic())
            .group(queue);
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

        private String exchange;

        private String queue;

        private String bindingKey;

        private Integer concurrency;

        private Duration timeout;

        public Builder exchange(String exchange) {
            this.exchange = exchange;
            return this;
        }

        public Builder queue(String queue) {
            this.queue = queue;
            return this;
        }

        public Builder bindingKey(String bindingKey) {
            this.bindingKey = bindingKey;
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

        public RabbitmqSubscriptionSpec build() {
            return new RabbitmqSubscriptionSpec(this);
        }

    }

}
