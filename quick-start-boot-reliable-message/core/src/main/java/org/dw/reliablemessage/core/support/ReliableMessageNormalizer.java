package org.dw.reliablemessage.core.support;

import java.time.Instant;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageBody;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;

import quick.start.boot.core.utils.UniqueIdGeneratorUtil;

/**
 * 可靠消息标准化器。
 */
public class ReliableMessageNormalizer {

    private final ReliableMessageDigestGenerator digestGenerator;
    private final String sourceSystem;

    public ReliableMessageNormalizer(ReliableMessageDigestGenerator digestGenerator, String sourceSystem) {
        this.digestGenerator = digestGenerator;
        this.sourceSystem = sourceSystem;
    }

    public ReliableMessage<?> normalize(ReliableMessage<?> source) {
        if (source == null) {
            throw new ReliableMessageConfigurationException("消息不能为空");
        }
        if (source.getTopic() == null || source.getTopic().isBlank()) {
            throw new ReliableMessageConfigurationException("消息 topic 不能为空");
        }
        if (source.getType() == null || source.getType().isBlank()) {
            throw new ReliableMessageConfigurationException("消息 type 不能为空");
        }
        if (source.getBody() == null) {
            throw new ReliableMessageConfigurationException("消息 body 不能为空");
        }
        String messageKey = source.getBody().messageKey();
        ReliableMessageHeader header = source.getHeader();
        Instant createdAt = header == null || header.createdAt() == null ? Instant.now() : header.createdAt();
        String messageId = header == null || header.messageId() == null || header.messageId().isBlank()
                ? UniqueIdGeneratorUtil.generateStringId()
                : header.messageId();
        String sourceMessageId = header == null || header.sourceMessageId() == null || header.sourceMessageId().isBlank()
                ? messageId
                : header.sourceMessageId();
        ReliableMessageHeader normalizedHeader = new ReliableMessageHeader(
                messageId,
                sourceMessageId,
                header == null || header.sourceSystem() == null || header.sourceSystem().isBlank() ? sourceSystem : header.sourceSystem(),
                header == null || header.sourceHost() == null || header.sourceHost().isBlank()
                        ? ReliableMessageHostResolver.localHostAddress() : header.sourceHost(),
                createdAt
        );
        ReliableMessage<Object> normalized = new ReliableMessage<>();
        normalized.setTopic(source.getTopic());
        normalized.setType(source.getType());
        normalized.setSubtype(source.getSubtype());
        normalized.setStatus(source.getStatus() == null ? ReliableMessageStatus.READY : source.getStatus());
        normalized.setBusinessDigest(source.getBusinessDigest());
        normalized.setHeader(normalizedHeader);
        normalized.setBody(new ReliableMessageBody<>(messageKey == null || messageKey.isBlank() ? messageId : messageKey, source.getPayload()));
        normalized.setDigest(source.getDigest() == null || source.getDigest().isBlank() ? digestGenerator.generate(normalized) : source.getDigest());
        return normalized;
    }
}
