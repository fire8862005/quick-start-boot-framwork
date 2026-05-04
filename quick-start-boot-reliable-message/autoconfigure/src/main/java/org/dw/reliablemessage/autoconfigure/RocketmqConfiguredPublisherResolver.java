package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqDestination;
import org.springframework.core.env.Environment;

/**
 * RocketMQ 逻辑发布器解析器。
 */
public class RocketmqConfiguredPublisherResolver implements ReliableMessagePublisherResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public RocketmqConfiguredPublisherResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Rocketmq.RocketmqPublisher rocketmqPublisher = properties.getRocketmq().getPublishers().get(resolvedName);
        if (rocketmqPublisher == null) {
            throw new ReliableMessageConfigurationException("未找到 RocketMQ 发布绑定配置: " + resolvedName);
        }
        RocketmqDestination destination = resolveDestination(resolvedName, rocketmqPublisher);
        String type = requireText(logicalPublisher.getType(), "逻辑发布器缺少 type: " + resolvedName);
        String subtype = resolveSubtype(logicalPublisher);
        String sourceSystem = resolveSourceSystem(logicalPublisher);
        Duration syncTimeout = logicalPublisher.getSyncTimeout() != null
                ? logicalPublisher.getSyncTimeout()
                : properties.getProducer().getDefaultSyncTimeout();
        return new ResolvedPublisherDefinition(
                destination.toTopic(),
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

    private RocketmqDestination resolveDestination(String publisherName,
                                                   ReliableMessageProperties.Rocketmq.RocketmqPublisher publisher) {
        String binding = resolveText(publisher.getBinding());
        String topic = resolveText(publisher.getTopic());
        String tag = resolveText(publisher.getTag());
        String messageGroup = resolveText(publisher.getMessageGroup());
        if (!binding.isBlank() && (!topic.isBlank() || !tag.isBlank() || !messageGroup.isBlank())) {
            throw new ReliableMessageConfigurationException("RocketMQ 发布绑定不能同时配置 binding 和显式 topic/tag/messageGroup: " + publisherName);
        }
        if (binding.isBlank() && topic.isBlank()) {
            throw new ReliableMessageConfigurationException("RocketMQ 发布绑定必须配置 binding 或 topic: " + publisherName);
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
