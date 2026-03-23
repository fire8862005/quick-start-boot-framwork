package org.dw.reliablemessage.core.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageBody;

/**
 * 消息摘要生成器。
 */
public class ReliableMessageDigestGenerator {

    private final ObjectMapper objectMapper;

    public ReliableMessageDigestGenerator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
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
            digestPayload.put("messageId", message.getHeader() == null ? null : message.getHeader().messageId());
            digestPayload.put("createdAt", message.getHeader() == null ? null : message.getHeader().createdAt());
            digestPayload.put("messageKey", message.getMessageKey());
            digestPayload.put("payload", message.getPayload());
            byte[] jsonBytes = objectMapper.writeValueAsBytes(digestPayload);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(jsonBytes);
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                builder.append(String.format("%02x", current));
            }
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("生成消息摘要失败", exception);
        }
    }

    public String serialize(ReliableMessage<?> message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (Exception exception) {
            throw new IllegalStateException("序列化可靠消息失败", exception);
        }
    }

    public ReliableMessage<?> deserialize(String json) {
        try {
            return objectMapper.readValue(json.getBytes(StandardCharsets.UTF_8), ReliableMessage.class);
        } catch (Exception exception) {
            throw new IllegalStateException("反序列化可靠消息失败", exception);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> ReliableMessage<T> deserialize(String json, Class<T> payloadType) {
        try {
            ReliableMessage<?> rawMessage = deserialize(json);
            Object rawPayload = rawMessage.getPayload();
            T typedPayload = rawPayload == null ? null : objectMapper.convertValue(rawPayload, payloadType);
            ReliableMessage<T> typedMessage = new ReliableMessage<>();
            typedMessage.setTopic(rawMessage.getTopic());
            typedMessage.setType(rawMessage.getType());
            typedMessage.setSubtype(rawMessage.getSubtype());
            typedMessage.setStatus(rawMessage.getStatus());
            typedMessage.setDigest(rawMessage.getDigest());
            typedMessage.setBusinessDigest(rawMessage.getBusinessDigest());
            typedMessage.setHeader(rawMessage.getHeader());
            typedMessage.setBody(new ReliableMessageBody<>(rawMessage.getMessageKey(), typedPayload));
            return typedMessage;
        } catch (Exception exception) {
            throw new IllegalStateException("按目标类型反序列化可靠消息失败", exception);
        }
    }
}
