package org.dw.reliablemessage.core.support;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageBody;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.model.generated.ReliableMessageMapper;

import quick.start.boot.core.utils.UniqueIdGeneratorUtil;

/**
 * 可靠消息标准化器。
 */
public class ReliableMessageNormalizer {

    private static final Log LOGGER = LogFactory.getLog(ReliableMessageNormalizer.class);
    private static final AtomicBoolean FALLBACK_DIGEST_WARNED = new AtomicBoolean();

    private final ReliableMessageDigestGenerator digestGenerator;
    private final ReliableMessageMapper messageMapper;
    private final String sourceSystem;

    public ReliableMessageNormalizer(ReliableMessageDigestGenerator digestGenerator, ReliableMessageMapper messageMapper,
                                     String sourceSystem) {
        this.digestGenerator = digestGenerator;
        this.messageMapper = messageMapper;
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
        ReliableMessage<Object> normalized = copyMessage(source);
        // mapper 负责保留原消息字段，标准化流程只覆盖框架需要补齐或归一化的字段。
        normalized.setStatus(source.getStatus() == null ? ReliableMessageStatus.READY : source.getStatus());
        normalized.setHeader(normalizedHeader);
        normalized.setBody(new ReliableMessageBody<>(messageKey == null || messageKey.isBlank() ? messageId : messageKey, source.getPayload()));
        boolean needsFallbackDigest = source.getDigest() == null || source.getDigest().isBlank();
        if (needsFallbackDigest && (source.getBusinessDigest() == null || source.getBusinessDigest().isBlank())) {
            warnFallbackDigestIfNecessary();
        }
        normalized.setDigest(needsFallbackDigest ? digestGenerator.generate(normalized) : source.getDigest());
        return normalized;
    }

    private void warnFallbackDigestIfNecessary() {
        if (!FALLBACK_DIGEST_WARNED.compareAndSet(false, true)) {
            return;
        }
        LOGGER.warn("可靠消息未显式设置 businessDigest，当前将使用框架兜底 digest 策略。"
                + "兜底策略基于 topic/type/subtype/messageKey/payload 生成稳定摘要，不再包含 messageId/createdAt。"
                + "如果相同 messageKey 和 payload 在业务上可能代表不同合法消息，请显式设置 businessDigest "
                + "或在命名发布器中配置 businessDigestTemplate。");
    }

    @SuppressWarnings("unchecked")
    private ReliableMessage<Object> copyMessage(ReliableMessage<?> source) {
        return (ReliableMessage<Object>) messageMapper.convertToReliableMessage(source);
    }
}
