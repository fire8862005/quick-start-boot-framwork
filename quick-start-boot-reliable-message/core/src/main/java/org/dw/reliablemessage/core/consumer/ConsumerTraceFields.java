package org.dw.reliablemessage.core.consumer;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;

import quick.start.boot.core.attribute.AttributeKey;

/**
 * 消费链路 trace 字段拼装工具。
 *
 * <p>
 * 这里只处理日志字段的空值兜底和 transport/framework 属性映射，不承载消费状态迁移，避免编排器主流程被重复字段拼装细节淹没。
 * </p>
 */
final class ConsumerTraceFields {

    private ConsumerTraceFields() {
    }

    static Map<String, String> receive(RegisteredListener registeredListener, TransportMessageRecord record,
            String code, String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(record.topic(),
                registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, record.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, registeredListener.definition().getId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, registeredListener.definition().getGroup());
        fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(record.partition()));
        if (record.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(record.offset()));
        }
        if (record.cursor() != null) {
            fields.put(ReliableMessageTraceLogKeys.CURSOR, record.cursor());
        }
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.DIGEST, ReliableMessageTraceLogKeys.DIGEST);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.MESSAGE_KEY,
                ReliableMessageTraceLogKeys.MESSAGE_KEY);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.TYPE, ReliableMessageTraceLogKeys.TYPE);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.SUBTYPE, ReliableMessageTraceLogKeys.SUBTYPE);
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        return fields;
    }

    static Map<String, String> message(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> message, String code, String result) {
        Map<String, String> fields = receive(registeredListener, record, code, result);
        if (message != null) {
            fields.put(ReliableMessageTraceLogKeys.DIGEST, message.getDigest());
            fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, message.getMessageKey());
            fields.put(ReliableMessageTraceLogKeys.TYPE, message.getType());
            fields.put(ReliableMessageTraceLogKeys.SUBTYPE, message.getSubtype());
        }
        return fields;
    }

    static Map<String, String> parked(RegisteredListener registeredListener, ConsumerParkedRecord parkedRecord) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(parkedRecord.topic(),
                registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, parkedRecord.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, parkedRecord.listenerId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, parkedRecord.groupId());
        if (parkedRecord.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(parkedRecord.partition()));
        }
        if (parkedRecord.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(parkedRecord.offset()));
        }
        putIfNotBlank(fields, ReliableMessageTraceLogKeys.DIGEST, parkedRecord.digest());
        putIfNotBlank(fields, ReliableMessageTraceLogKeys.MESSAGE_KEY, parkedRecord.messageKey());
        putIfNotBlank(fields, ReliableMessageTraceLogKeys.TYPE, parkedRecord.type());
        putIfNotBlank(fields, ReliableMessageTraceLogKeys.SUBTYPE, parkedRecord.subtype());
        fields.put(ReliableMessageTraceLogKeys.CODE, parkedRecord.code());
        fields.put(ReliableMessageTraceLogKeys.RESULT, "parked");
        return fields;
    }

    static Map<String, String> parkFailure(RegisteredListener registeredListener, TransportMessageRecord record,
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage, String code, String result) {
        if (decodedMessage != null) {
            return message(registeredListener, record, decodedMessage, code, result);
        }
        return receive(registeredListener, record, code, result);
    }

    static Map<String, String> ack(RegisteredListener registeredListener, TransportMessageRecord record,
            String groupId) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(record.topic(),
                registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, record.topic());
        fields.put(ReliableMessageTraceLogKeys.GROUP, groupId);
        fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(record.partition()));
        if (record.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(record.offset()));
        }
        if (record.cursor() != null) {
            fields.put(ReliableMessageTraceLogKeys.CURSOR, record.cursor());
        }
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.DIGEST, ReliableMessageTraceLogKeys.DIGEST);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.MESSAGE_KEY,
                ReliableMessageTraceLogKeys.MESSAGE_KEY);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.TYPE, ReliableMessageTraceLogKeys.TYPE);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.SUBTYPE, ReliableMessageTraceLogKeys.SUBTYPE);
        fields.put(ReliableMessageTraceLogKeys.CODE, "0");
        fields.put(ReliableMessageTraceLogKeys.RESULT, "ack");
        return fields;
    }

    static Map<String, String> blocked(RegisteredListener registeredListener, TransportMessageRecord record,
            String groupId, RecordProcessResult blockedResult) {
        Map<String, String> fields = ack(registeredListener, record, groupId);
        fields.put(ReliableMessageTraceLogKeys.CODE, blockedResult.code());
        fields.put(ReliableMessageTraceLogKeys.RESULT, "blocked-by-" + blockedResult.observationResult());
        return fields;
    }

    static Map<String, String> retry(RegisteredListener registeredListener, ConsumerRetryRecord retryRecord,
            String code, String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(retryRecord.topic(),
                registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, retryRecord.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, retryRecord.listenerId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, retryRecord.groupId());
        if (retryRecord.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(retryRecord.partition()));
        }
        if (retryRecord.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(retryRecord.offset()));
        }
        fields.put(ReliableMessageTraceLogKeys.DIGEST, retryRecord.digest());
        fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, retryRecord.messageKey());
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        return fields;
    }

    static String describeFailure(Exception exception) {
        Throwable current = exception;
        Throwable deepest = exception;
        while (current != null) {
            deepest = current;
            current = current.getCause();
        }
        String message = deepest == null ? null : deepest.getMessage();
        if (message == null || message.isBlank()) {
            message = exception == null ? null : exception.getMessage();
        }
        return message == null || message.isBlank() ? "消费处理失败" : message;
    }

    static String traceAttribute(TransportMessageRecord record, String key) {
        String value = record.attributes().get(key);
        return value == null ? "" : value;
    }

    static String frameworkAttribute(TransportMessageRecord record, AttributeKey<String> key) {
        String value = record.getAttribute(key);
        return value == null ? "" : value;
    }

    static String safeString(String value) {
        return value == null ? "" : value;
    }

    static String digest(TransportMessageRecord record) {
        String digest = record.getAttribute(ReliableMessageAttributeKeys.DIGEST);
        return digest == null ? "" : digest;
    }

    private static void copyIfPresent(TransportMessageRecord record, Map<String, String> target,
            AttributeKey<String> sourceKey, String targetKey) {
        String value = record.getAttribute(sourceKey);
        if (value != null && !value.isBlank()) {
            target.put(targetKey, value);
        }
    }

    private static void putIfNotBlank(Map<String, String> fields, String key, String value) {
        if (value != null && !value.isBlank()) {
            fields.put(key, value);
        }
    }

}
