package org.dw.reliablemessage.autoconfigure;

import java.util.Objects;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.pulsar.api.spec.PulsarSubscriptionType;
import org.springframework.core.env.Environment;

/**
 * Pulsar 逻辑订阅解析器。
 */
public class PulsarConfiguredSubscriptionResolver implements ReliableMessageSubscriptionResolver {

    private static final String PERSISTENT_PREFIX = "persistent://";
    private static final String NON_PERSISTENT_PREFIX = "non-persistent://";

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public PulsarConfiguredSubscriptionResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Pulsar.PulsarSubscription pulsarSubscription = properties.getPulsar().getSubscriptions().get(resolvedName);
        if (logicalSubscription == null && pulsarSubscription == null) {
            return null;
        }
        if (pulsarSubscription == null) {
            throw new ReliableMessageConfigurationException("未找到 Pulsar 订阅绑定配置: " + resolvedName);
        }
        if (logicalSubscription == null) {
            logicalSubscription = new ReliableMessageProperties.Subscription();
        }
        String topic = resolvePulsarTopic(resolvedName, pulsarSubscription);
        String subscriptionType = resolveSubscriptionType(resolvedName, pulsarSubscription);
        Integer concurrency = pulsarSubscription.getConcurrency() != null
                ? pulsarSubscription.getConcurrency()
                : logicalSubscription.getConcurrency();
        validateConcurrency(resolvedName, concurrency, subscriptionType);
        return new ResolvedSubscriptionDefinition(
                topic,
                requireText(pulsarSubscription.getSubscriptionName(), "Pulsar 订阅绑定缺少 subscription-name: " + resolvedName),
                "",
                subscriptionType,
                concurrency,
                pulsarSubscription.getTimeout() != null ? pulsarSubscription.getTimeout() : logicalSubscription.getTimeout(),
                logicalSubscription.getFailurePolicy() == null ? ConsumerFailurePolicy.BLOCK : logicalSubscription.getFailurePolicy()
        );
    }

    private String resolvePulsarTopic(String subscriptionName,
                                      ReliableMessageProperties.Pulsar.PulsarSubscription pulsarSubscription) {
        String binding = resolveText(pulsarSubscription.getBinding());
        boolean hasDirectDestination = hasDestination(resolveText(pulsarSubscription.getTenant()),
                resolveText(pulsarSubscription.getNamespace()), resolveText(pulsarSubscription.getTopic()));
        if (!binding.isBlank() && hasDirectDestination) {
            throw new ReliableMessageConfigurationException("Pulsar 订阅绑定不能同时配置 binding 和显式 destination: " + subscriptionName);
        }
        if (binding.isBlank() && !hasDirectDestination) {
            throw new ReliableMessageConfigurationException("Pulsar 订阅绑定必须配置 binding 或显式 destination: " + subscriptionName);
        }
        if (!binding.isBlank()) {
            ReliableMessageProperties.Pulsar.PulsarBinding pulsarBinding = properties.getPulsar().getBindings().get(binding);
            if (pulsarBinding == null) {
                throw new ReliableMessageConfigurationException("未找到 Pulsar destination 模板: " + binding);
            }
            return buildPersistentTopic(binding, pulsarBinding.getTenant(), pulsarBinding.getNamespace(), pulsarBinding.getTopic());
        }
        return buildPersistentTopic(subscriptionName, pulsarSubscription.getTenant(), pulsarSubscription.getNamespace(), pulsarSubscription.getTopic());
    }

    private String resolveSubscriptionType(String subscriptionName,
                                           ReliableMessageProperties.Pulsar.PulsarSubscription pulsarSubscription) {
        String configuredType = resolveText(pulsarSubscription.getSubscriptionType());
        if (configuredType.isBlank()) {
            return PulsarSubscriptionType.EXCLUSIVE.name();
        }
        try {
            return PulsarSubscriptionType.valueOf(configuredType.toUpperCase()).name();
        } catch (IllegalArgumentException exception) {
            throw new ReliableMessageConfigurationException("Pulsar 订阅绑定配置了未知 subscription-type: " + subscriptionName + " -> " + configuredType);
        }
    }

    private void validateConcurrency(String subscriptionName, Integer concurrency, String subscriptionType) {
        if (concurrency == null || concurrency <= 1) {
            return;
        }
        if (!PulsarSubscriptionType.SHARED.name().equals(subscriptionType)
                && !PulsarSubscriptionType.KEY_SHARED.name().equals(subscriptionType)) {
            throw new ReliableMessageConfigurationException("Pulsar 订阅并发大于 1 时，subscription-type 必须是 SHARED 或 KEY_SHARED: " + subscriptionName);
        }
    }

    private boolean hasDestination(String tenant, String namespace, String topic) {
        return !topic.isBlank() && (topic.startsWith(PERSISTENT_PREFIX) || topic.startsWith(NON_PERSISTENT_PREFIX)
                || (!tenant.isBlank() && !namespace.isBlank()));
    }

    private String buildPersistentTopic(String name, String tenant, String namespace, String topic) {
        String resolvedTopic = requireText(topic, "Pulsar destination 缺少 topic: " + name);
        if (resolvedTopic.startsWith(PERSISTENT_PREFIX) || resolvedTopic.startsWith(NON_PERSISTENT_PREFIX)) {
            return resolvedTopic;
        }
        return PERSISTENT_PREFIX
                + requireText(tenant, "Pulsar destination 缺少 tenant: " + name)
                + "/"
                + requireText(namespace, "Pulsar destination 缺少 namespace: " + name)
                + "/"
                + resolvedTopic;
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
