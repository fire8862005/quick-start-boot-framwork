package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.springframework.core.env.Environment;

/**
 * Kafka 逻辑发布器解析器。
 * <p>
 * Kafka 的 binding/template 规则集中放在这里，避免通用 Gateway 直接感知 Kafka 配置细节。
 */
public class KafkaConfiguredPublisherResolver implements ReliableMessagePublisherResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public KafkaConfiguredPublisherResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher = properties.getKafka().getPublishers().get(resolvedName);
        if (kafkaPublisher == null) {
            throw new ReliableMessageConfigurationException("未找到 Kafka 发布绑定配置: " + resolvedName);
        }
        String topic = resolveKafkaTopic(resolvedName, kafkaPublisher);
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

    private String resolveKafkaTopic(String publisherName, ReliableMessageProperties.Kafka.KafkaPublisher kafkaPublisher) {
        String binding = resolveText(kafkaPublisher.getBinding());
        String topic = resolveText(kafkaPublisher.getTopic());
        if (!binding.isBlank() && !topic.isBlank()) {
            throw new ReliableMessageConfigurationException("Kafka 发布绑定不能同时配置 binding 和 topic: " + publisherName);
        }
        if (binding.isBlank() && topic.isBlank()) {
            throw new ReliableMessageConfigurationException("Kafka 发布绑定必须配置 binding 或 topic: " + publisherName);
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
