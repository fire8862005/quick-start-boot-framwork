package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.util.Objects;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.springframework.core.env.Environment;

/**
 * RabbitMQ 逻辑发布器解析器。
 */
public class RabbitmqConfiguredPublisherResolver implements ReliableMessagePublisherResolver {

    private final ReliableMessageProperties properties;
    private final Environment environment;

    public RabbitmqConfiguredPublisherResolver(ReliableMessageProperties properties,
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
        ReliableMessageProperties.Rabbitmq.RabbitmqPublisher rabbitmqPublisher = properties.getRabbitmq().getPublishers().get(resolvedName);
        if (rabbitmqPublisher == null) {
            throw new ReliableMessageConfigurationException("未找到 RabbitMQ 发布绑定配置: " + resolvedName);
        }
        RabbitmqDestination destination = resolveDestination(resolvedName, rabbitmqPublisher);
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

    private RabbitmqDestination resolveDestination(String publisherName,
                                                   ReliableMessageProperties.Rabbitmq.RabbitmqPublisher publisher) {
        String binding = resolveText(publisher.getBinding());
        String exchange = resolveText(publisher.getExchange());
        String routingKey = resolveText(publisher.getRoutingKey());
        if (!binding.isBlank() && (!exchange.isBlank() || !routingKey.isBlank())) {
            throw new ReliableMessageConfigurationException("RabbitMQ 发布绑定不能同时配置 binding 和显式 exchange/routingKey: " + publisherName);
        }
        if (binding.isBlank() && exchange.isBlank() && routingKey.isBlank()) {
            throw new ReliableMessageConfigurationException("RabbitMQ 发布绑定必须配置 binding 或 exchange/routingKey: " + publisherName);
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
            ).requireProducerDestination();
        }
        return new RabbitmqDestination(exchange, routingKey, "", "").requireProducerDestination();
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
