package org.dw.reliablemessage.autoconfigure;

import java.util.Objects;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.springframework.core.env.Environment;

/**
 * Kafka 逻辑订阅解析器。
 * <p>
 * Kafka 的 binding/template 展开和字段优先级集中放在这里，避免监听器注册器直接耦合 Kafka 配置树。
 */
public class KafkaConfiguredSubscriptionResolver implements ReliableMessageSubscriptionResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public KafkaConfiguredSubscriptionResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Kafka.KafkaSubscription kafkaSubscription = properties.getKafka().getSubscriptions().get(resolvedName);
        if (logicalSubscription == null && kafkaSubscription == null) {
            return null;
        }
        if (kafkaSubscription == null) {
            throw new ReliableMessageConfigurationException("未找到 Kafka 订阅绑定配置: " + resolvedName);
        }
        if (logicalSubscription == null) {
            logicalSubscription = new ReliableMessageProperties.Subscription();
        }
        String topic = resolveKafkaTopic(resolvedName, kafkaSubscription);
        Integer concurrency = kafkaSubscription.getConcurrency() != null
                ? kafkaSubscription.getConcurrency()
                : logicalSubscription.getConcurrency();
        return new ResolvedSubscriptionDefinition(
                topic,
                requireText(kafkaSubscription.getGroup(), "Kafka 订阅绑定缺少 group: " + resolvedName),
                resolveText(kafkaSubscription.getClientIdPrefix()),
                "",
                concurrency,
                kafkaSubscription.getTimeout() != null ? kafkaSubscription.getTimeout() : logicalSubscription.getTimeout(),
                logicalSubscription.getFailurePolicy() == null ? ConsumerFailurePolicy.BLOCK : logicalSubscription.getFailurePolicy(),
                logicalSubscription.toRetryOptions(),
                logicalSubscription.isRetryConfigured()
        );
    }

    private String resolveKafkaTopic(String subscriptionName,
                                     ReliableMessageProperties.Kafka.KafkaSubscription kafkaSubscription) {
        String binding = resolveText(kafkaSubscription.getBinding());
        String topic = resolveText(kafkaSubscription.getTopic());
        if (!binding.isBlank() && !topic.isBlank()) {
            throw new ReliableMessageConfigurationException("Kafka 订阅绑定不能同时配置 binding 和 topic: " + subscriptionName);
        }
        if (binding.isBlank() && topic.isBlank()) {
            throw new ReliableMessageConfigurationException("Kafka 订阅绑定必须配置 binding 或 topic: " + subscriptionName);
        }
        if (!binding.isBlank()) {
            ReliableMessageProperties.Kafka.KafkaBinding kafkaBinding = properties.getKafka().getBindings().get(binding);
            if (kafkaBinding == null) {
                throw new ReliableMessageConfigurationException("未找到 Kafka destination 模板: " + binding);
            }
            return requireText(kafkaBinding.getTopic(), "Kafka destination 模板缺少 topic: " + binding);
        }
        return topic;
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
