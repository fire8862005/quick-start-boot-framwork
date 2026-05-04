package org.dw.reliablemessage.autoconfigure;

import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.springframework.core.env.Environment;

/**
 * RabbitMQ 逻辑订阅解析器。
 */
public class RabbitmqConfiguredSubscriptionResolver implements ReliableMessageSubscriptionResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public RabbitmqConfiguredSubscriptionResolver(ReliableMessageProperties properties,
                                                  Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public ResolvedSubscriptionDefinition resolveRequired(String subscriptionName) {
        ResolvedSubscriptionDefinition resolved = resolveOptional(subscriptionName);
        if (resolved == null) {
            throw new ReliableMessageConfigurationException("未找到逻辑订阅配置: " + subscriptionName);
        }
        return resolved;
    }

    @Override
    public ResolvedSubscriptionDefinition resolveOptional(String subscriptionName) {
        String resolvedName = resolveText(subscriptionName);
        if (resolvedName.isBlank()) {
            return null;
        }
        ReliableMessageProperties.Subscription logicalSubscription = properties.getSubscriptions().get(resolvedName);
        ReliableMessageProperties.Rabbitmq.RabbitmqSubscription rabbitmqSubscription = properties.getRabbitmq().getSubscriptions().get(resolvedName);
        if (logicalSubscription == null && rabbitmqSubscription == null) {
            return null;
        }
        if (rabbitmqSubscription == null) {
            throw new ReliableMessageConfigurationException("未找到 RabbitMQ 订阅绑定配置: " + resolvedName);
        }
        if (logicalSubscription == null) {
            logicalSubscription = new ReliableMessageProperties.Subscription();
        }
        RabbitmqDestination destination = resolveDestination(resolvedName, rabbitmqSubscription);
        Integer concurrency = logicalSubscription.getConcurrency();
        return new ResolvedSubscriptionDefinition(
                destination.toTopic(),
                requireText(destination.queue(), "RabbitMQ 订阅绑定缺少 queue: " + resolvedName),
                "",
                "",
                concurrency,
                logicalSubscription.getTimeout(),
                logicalSubscription.getFailurePolicy() == null ? ConsumerFailurePolicy.BLOCK : logicalSubscription.getFailurePolicy(),
                logicalSubscription.toRetryOptions(),
                logicalSubscription.isRetryConfigured()
        );
    }

    private RabbitmqDestination resolveDestination(String subscriptionName,
                                                   ReliableMessageProperties.Rabbitmq.RabbitmqSubscription subscription) {
        String binding = resolveText(subscription.getBinding());
        String exchange = resolveText(subscription.getExchange());
        String queue = resolveText(subscription.getQueue());
        String bindingKey = resolveText(subscription.getBindingKey());
        if (!binding.isBlank() && (!exchange.isBlank() || !queue.isBlank() || !bindingKey.isBlank())) {
            throw new ReliableMessageConfigurationException("RabbitMQ 订阅绑定不能同时配置 binding 和显式 destination: " + subscriptionName);
        }
        if (binding.isBlank() && queue.isBlank()) {
            throw new ReliableMessageConfigurationException("RabbitMQ 订阅绑定至少需要 queue: " + subscriptionName);
        }
        if (!binding.isBlank()) {
            ReliableMessageProperties.Rabbitmq.RabbitmqBinding rabbitmqBinding = properties.getRabbitmq().getBindings().get(binding);
            if (rabbitmqBinding == null) {
                throw new ReliableMessageConfigurationException("未找到 RabbitMQ destination 模板: " + binding);
            }
            return new RabbitmqDestination(
                    resolveText(rabbitmqBinding.getExchange()),
                    resolveText(rabbitmqBinding.getRoutingKey()),
                    resolveText(rabbitmqBinding.getQueue()),
                    resolveText(rabbitmqBinding.getBindingKey())
            ).requireConsumerDestination();
        }
        return new RabbitmqDestination(exchange, "", queue, bindingKey).requireConsumerDestination();
    }

    private String requireText(String value, String message) {
        String text = resolveText(value);
        if (text.isBlank()) {
            throw new ReliableMessageConfigurationException(message);
        }
        return text;
    }

    private String resolveText(String value) {
        return environment.resolvePlaceholders(Objects.requireNonNullElse(value, "")).trim();
    }
}
