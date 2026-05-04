package org.dw.reliablemessage.autoconfigure;

import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqDestination;
import org.springframework.core.env.Environment;

/**
 * RocketMQ 逻辑订阅解析器。
 */
public class RocketmqConfiguredSubscriptionResolver implements ReliableMessageSubscriptionResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public RocketmqConfiguredSubscriptionResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Rocketmq.RocketmqSubscription rocketmqSubscription = properties.getRocketmq().getSubscriptions().get(resolvedName);
        if (logicalSubscription == null && rocketmqSubscription == null) {
            return null;
        }
        if (rocketmqSubscription == null) {
            throw new ReliableMessageConfigurationException("未找到 RocketMQ 订阅绑定配置: " + resolvedName);
        }
        if (logicalSubscription == null) {
            logicalSubscription = new ReliableMessageProperties.Subscription();
        }
        RocketmqDestination destination = resolveDestination(resolvedName, rocketmqSubscription);
        Integer concurrency = logicalSubscription.getConcurrency();
        return new ResolvedSubscriptionDefinition(
                destination.toTopic(),
                requireText(rocketmqSubscription.getConsumerGroup(), "RocketMQ 订阅绑定缺少 consumerGroup: " + resolvedName),
                "",
                "",
                concurrency,
                logicalSubscription.getTimeout(),
                logicalSubscription.getFailurePolicy() == null ? ConsumerFailurePolicy.BLOCK : logicalSubscription.getFailurePolicy(),
                logicalSubscription.toRetryOptions(),
                logicalSubscription.isRetryConfigured()
        );
    }

    private RocketmqDestination resolveDestination(String subscriptionName,
                                                   ReliableMessageProperties.Rocketmq.RocketmqSubscription subscription) {
        String binding = resolveText(subscription.getBinding());
        String topic = resolveText(subscription.getTopic());
        String tag = resolveText(subscription.getTag());
        String messageGroup = resolveText(subscription.getMessageGroup());
        if (!binding.isBlank() && (!topic.isBlank() || !tag.isBlank() || !messageGroup.isBlank())) {
            throw new ReliableMessageConfigurationException("RocketMQ 订阅绑定不能同时配置 binding 和显式 topic/tag/messageGroup: " + subscriptionName);
        }
        if (binding.isBlank() && topic.isBlank()) {
            throw new ReliableMessageConfigurationException("RocketMQ 订阅绑定必须配置 binding 或 topic: " + subscriptionName);
        }
        if (!binding.isBlank()) {
            ReliableMessageProperties.Rocketmq.RocketmqBinding rocketmqBinding = properties.getRocketmq().getBindings().get(binding);
            if (rocketmqBinding == null) {
                throw new ReliableMessageConfigurationException("未找到 RocketMQ destination 模板: " + binding);
            }
            return new RocketmqDestination(
                    requireText(rocketmqBinding.getTopic(), "RocketMQ destination 模板缺少 topic: " + binding),
                    resolveText(rocketmqBinding.getTag()),
                    ""
            );
        }
        return new RocketmqDestination(topic, tag, messageGroup);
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
