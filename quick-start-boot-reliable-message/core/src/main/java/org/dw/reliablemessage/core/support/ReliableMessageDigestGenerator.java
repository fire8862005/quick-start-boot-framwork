package org.dw.reliablemessage.core.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageBody;
import org.dw.reliablemessage.api.model.generated.ReliableMessageMapper;

/**
 * 消息摘要生成器。
 */
public class ReliableMessageDigestGenerator {

    private final ObjectMapper objectMapper;

    private final ReliableMessageMapper messageMapper;

    public ReliableMessageDigestGenerator(ObjectMapper objectMapper, ReliableMessageMapper messageMapper) {
        this.objectMapper = objectMapper;
        this.messageMapper = messageMapper;
    }

    public String generate(ReliableMessage<?> message) {
        try {
            if (message.getBusinessDigest() != null && !message.getBusinessDigest().isBlank()) {
                return message.getBusinessDigest().trim();
            }
            Map<String, Object> digestPayload = new LinkedHashMap<>();
            digestPayload.put("topic", message.getTopic());
            digestPayload.put("type", message.getType());
            digestPayload.put("subtype", message.getSubtype());
            digestPayload.put("messageKey", message.getMessageKey());
            digestPayload.put("payload", message.getPayload());
            byte[] jsonBytes = objectMapper.writeValueAsBytes(digestPayload);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(jsonBytes);
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                builder.append(String.format("%02x", current));
            }
            return builder.toString();
        }
        catch (Exception exception) {
            throw new IllegalStateException("生成消息摘要失败", exception);
        }
    }

    public String serialize(ReliableMessage<?> message) {
        try {
            return objectMapper.writeValueAsString(message);
        }
        catch (Exception exception) {
            throw new IllegalStateException("序列化可靠消息失败", exception);
        }
    }

    public ReliableMessage<?> deserialize(String json) {
        try {
            return objectMapper.readValue(json.getBytes(StandardCharsets.UTF_8), ReliableMessage.class);
        }
        catch (Exception exception) {
            throw new IllegalStateException("反序列化可靠消息失败", exception);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> ReliableMessage<T> deserialize(String json, Class<T> payloadType) {
        try {
            ReliableMessage<?> rawMessage = deserialize(json);
            Object rawPayload = rawMessage.getPayload();
            T typedPayload = rawPayload == null ? null : objectMapper.convertValue(rawPayload, payloadType);
            ReliableMessage<T> typedMessage = copyMessage(rawMessage);
            // payload 需要按调用方声明的目标类型重新转换，其他消息字段保持 mapper 生成的同类型拷贝语义。
            typedMessage.setBody(new ReliableMessageBody<>(rawMessage.getMessageKey(), typedPayload));
            return typedMessage;
        }
        catch (Exception exception) {
            throw new IllegalStateException("按目标类型反序列化可靠消息失败", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> ReliableMessage<T> copyMessage(ReliableMessage<?> source) {
        return (ReliableMessage<T>) messageMapper.convertToReliableMessage(source);
    }

}
