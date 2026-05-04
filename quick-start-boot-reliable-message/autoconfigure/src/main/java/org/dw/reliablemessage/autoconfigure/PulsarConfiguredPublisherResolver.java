package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.springframework.core.env.Environment;

/**
 * Pulsar 逻辑发布器解析器。
 */
public class PulsarConfiguredPublisherResolver implements ReliableMessagePublisherResolver {

    private static final String PERSISTENT_PREFIX = "persistent://";
    private static final String NON_PERSISTENT_PREFIX = "non-persistent://";

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public PulsarConfiguredPublisherResolver(ReliableMessageProperties properties,
                                            Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public ResolvedPublisherDefinition resolveRequired(String publisherName) {
        String resolvedName = requireText(publisherName, "publisherName must not be blank");
        ReliableMessageProperties.Publisher logicalPublisher = properties.getPublishers().get(resolvedName);
        if (logicalPublisher == null) {
            throw new ReliableMessageConfigurationException("未找到逻辑发布器配置: " + resolvedName);
        }
        ReliableMessageProperties.Pulsar.PulsarPublisher pulsarPublisher = properties.getPulsar().getPublishers().get(resolvedName);
        if (pulsarPublisher == null) {
            throw new ReliableMessageConfigurationException("未找到 Pulsar 发布绑定配置: " + resolvedName);
        }
        String topic = resolvePulsarTopic(resolvedName, pulsarPublisher);
        String type = requireText(logicalPublisher.getType(), "逻辑发布器缺少 type: " + resolvedName);
        String subtype = resolveSubtype(logicalPublisher);
        String sourceSystem = resolveSourceSystem(logicalPublisher);
        Duration syncTimeout = logicalPublisher.getSyncTimeout() != null
                ? logicalPublisher.getSyncTimeout()
                : properties.getProducer().getDefaultSyncTimeout();
        return new ResolvedPublisherDefinition(
                topic,
                type,
                subtype,
                sourceSystem,
                resolvedName,
                resolveText(logicalPublisher.getBusinessDigestTemplate()),
                properties.getProducer().isStrictBusinessDigest(),
                syncTimeout,
                resolveReadyResendDelay(logicalPublisher),
                resolveDeadAfter(logicalPublisher),
                resolveMaxRetryTimes(logicalPublisher)
        );
    }

    private Duration resolveReadyResendDelay(ReliableMessageProperties.Publisher logicalPublisher) {
        return logicalPublisher.getReadyResendDelay() == null
                ? properties.getCompensation().getReadyResendDelay()
                : logicalPublisher.getReadyResendDelay();
    }

    private Duration resolveDeadAfter(ReliableMessageProperties.Publisher logicalPublisher) {
        return logicalPublisher.getDeadAfter() == null
                ? properties.getCompensation().getDeadAfter()
                : logicalPublisher.getDeadAfter();
    }

    private Integer resolveMaxRetryTimes(ReliableMessageProperties.Publisher logicalPublisher) {
        return logicalPublisher.getMaxRetryTimes() == null
                ? properties.getCompensation().getMaxRetryTimes()
                : logicalPublisher.getMaxRetryTimes();
    }

    private String resolvePulsarTopic(String publisherName, ReliableMessageProperties.Pulsar.PulsarPublisher pulsarPublisher) {
        String binding = resolveText(pulsarPublisher.getBinding());
        boolean hasDirectDestination = hasDestination(resolveText(pulsarPublisher.getTenant()),
                resolveText(pulsarPublisher.getNamespace()), resolveText(pulsarPublisher.getTopic()));
        if (!binding.isBlank() && hasDirectDestination) {
            throw new ReliableMessageConfigurationException("Pulsar 发布绑定不能同时配置 binding 和显式 destination: " + publisherName);
        }
        if (binding.isBlank() && !hasDirectDestination) {
            throw new ReliableMessageConfigurationException("Pulsar 发布绑定必须配置 binding 或显式 destination: " + publisherName);
        }
        if (!binding.isBlank()) {
            ReliableMessageProperties.Pulsar.PulsarBinding pulsarBinding = properties.getPulsar().getBindings().get(binding);
            if (pulsarBinding == null) {
                throw new ReliableMessageConfigurationException("未找到 Pulsar destination 模板: " + binding);
            }
            return buildPersistentTopic(binding, pulsarBinding.getTenant(), pulsarBinding.getNamespace(), pulsarBinding.getTopic());
        }
        return buildPersistentTopic(publisherName, pulsarPublisher.getTenant(), pulsarPublisher.getNamespace(), pulsarPublisher.getTopic());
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

    private String resolveSubtype(ReliableMessageProperties.Publisher logicalPublisher) {
        String subtype = resolveText(logicalPublisher.getSubtype());
        if (subtype.isBlank()) {
            subtype = resolveText(properties.getProducer().getDefaultSubtype());
        }
        return subtype.isBlank() ? "DEFAULT" : subtype;
    }

    private String resolveSourceSystem(ReliableMessageProperties.Publisher logicalPublisher) {
        String sourceSystem = resolveText(logicalPublisher.getSourceSystem());
        if (sourceSystem.isBlank()) {
            sourceSystem = resolveText(properties.getProducer().getDefaultSourceSystem());
        }
        return sourceSystem;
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
