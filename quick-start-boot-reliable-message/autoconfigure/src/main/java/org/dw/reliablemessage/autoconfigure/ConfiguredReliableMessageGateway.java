package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.core.gateway.ReliableMessageSendMetadataHolder;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;

/**
 * 带逻辑发布器解析能力的网关装饰器。
 * <p>
 * 业务侧统一只面向一个 Gateway，Kafka 术语解析在这里通过命名发布器与 Kafka 绑定配置完成。
 */
public class ConfiguredReliableMessageGateway implements ReliableMessageGateway {

    private final ReliableMessageGateway delegate;
    private final ReliableMessagePublisherResolver publisherResolver;
    private final PublisherBusinessDigestResolver businessDigestResolver;

    public ConfiguredReliableMessageGateway(ReliableMessageGateway delegate,
                                            ReliableMessagePublisherResolver publisherResolver,
                                            PublisherBusinessDigestResolver businessDigestResolver) {
        this.delegate = delegate;
        this.publisherResolver = publisherResolver;
        this.businessDigestResolver = businessDigestResolver;
    }

    @Override
    public ReliableMessageSendResult sendSync(ReliableMessage<?> message) {
        return delegate.sendSync(message);
    }

    @Override
    public ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout) {
        return delegate.sendSync(message, timeout);
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message) {
        return delegate.sendAsync(message);
    }

    @Override
    public <T> ReliableMessageSendResult sendSync(String publisherName, String messageKey, T payload) {
        ResolvedPublisherDefinition publisher = publisherResolver.resolveRequired(publisherName);
        ReliableMessage<T> message = buildMessage(publisher, messageKey, payload);
        ReliableMessageSendMetadataHolder.set(new ReliableMessageSendMetadataHolder.SendMetadata(
                publisherName,
                ReliableMessageProviderDetector.detect(publisher.topic(), ""),
                publisher.readyResendDelay(),
                publisher.deadAfter(),
                publisher.maxRetryTimes()
        ));
        try {
            if (publisher.syncTimeout() != null) {
                return delegate.sendSync(message, publisher.syncTimeout());
            }
            return delegate.sendSync(message);
        } finally {
            ReliableMessageSendMetadataHolder.clear();
        }
    }

    @Override
    public <T> CompletableFuture<ReliableMessageSendResult> sendAsync(String publisherName, String messageKey, T payload) {
        ResolvedPublisherDefinition publisher = publisherResolver.resolveRequired(publisherName);
        ReliableMessage<T> message = buildMessage(publisher, messageKey, payload);
        ReliableMessageSendMetadataHolder.set(new ReliableMessageSendMetadataHolder.SendMetadata(
                publisherName,
                ReliableMessageProviderDetector.detect(publisher.topic(), ""),
                publisher.readyResendDelay(),
                publisher.deadAfter(),
                publisher.maxRetryTimes()
        ));
        try {
            return delegate.sendAsync(message);
        } finally {
            ReliableMessageSendMetadataHolder.clear();
        }
    }

    private <T> ReliableMessage<T> buildMessage(ResolvedPublisherDefinition publisher,
                                                String messageKey,
                                                T payload) {
        String key = requireText(messageKey, "messageKey must not be blank");
        ReliableMessage<T> message = ReliableMessage.of(publisher.topic(), publisher.type(), publisher.subtype(), key, payload);
        if (!publisher.sourceSystem().isBlank()) {
            message.setHeader(new ReliableMessageHeader(null, null, publisher.sourceSystem(), null, Instant.now()));
        }
        if (businessDigestResolver != null) {
            message.setBusinessDigest(businessDigestResolver.resolve(publisher, key, payload));
        }
        return message;
    }

    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
