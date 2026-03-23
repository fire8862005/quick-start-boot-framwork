package org.dw.reliablemessage.autoconfigure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

/**
 * 逻辑发布器 businessDigest 解析器。
 * <p>
 * 命名发布器模式下，优先把“业务语义身份”稳定下来，再交给框架生成/继承 digest，
 * 避免超时重试时因为 messageId、createdAt 变化导致同一业务请求被视为新消息。
 */
public class PublisherBusinessDigestResolver {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([^{}]+)}");
    private static final Log LOGGER = LogFactory.getLog(PublisherBusinessDigestResolver.class);
    private static final Set<String> WARNED_PUBLISHERS = ConcurrentHashMap.newKeySet();

    private final ObjectMapper objectMapper;

    public PublisherBusinessDigestResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String resolve(ResolvedPublisherDefinition publisher, String messageKey, Object payload) {
        String semanticKey = resolveSemanticKey(publisher, messageKey, payload);
        String rawIdentity = String.join("|",
                normalize(publisher.sourceSystem()),
                normalize(publisher.publisherName()),
                normalize(publisher.type()),
                normalize(publisher.subtype()),
                normalize(semanticKey));
        return sha256(rawIdentity);
    }

    private String resolveSemanticKey(ResolvedPublisherDefinition publisher, String messageKey, Object payload) {
        String template = publisher.businessDigestTemplate();
        if (template == null || template.isBlank()) {
            if (publisher.strictBusinessDigest()) {
                throw new ReliableMessageConfigurationException(
                        "逻辑发布器缺少 businessDigestTemplate，请显式声明稳定业务语义键: " + publisher.publisherName());
            }
            warnMissingTemplateIfNecessary(publisher);
            return defaultSemanticKey(messageKey, payload);
        }
        return renderTemplate(template, publisher, messageKey, payload);
    }

    private String defaultSemanticKey(String messageKey, Object payload) {
        return normalize(messageKey) + "|payloadHash=" + sha256(canonicalPayload(payload));
    }

    private String renderTemplate(String template,
                                  ResolvedPublisherDefinition publisher,
                                  String messageKey,
                                  Object payload) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder builder = new StringBuilder();
        int cursor = 0;
        while (matcher.find()) {
            builder.append(template, cursor, matcher.start());
            builder.append(resolvePlaceholder(matcher.group(1), publisher, messageKey, payload));
            cursor = matcher.end();
        }
        builder.append(template.substring(cursor));
        String rendered = builder.toString().trim();
        if (rendered.isBlank()) {
            throw new ReliableMessageConfigurationException(
                    "businessDigestTemplate 渲染结果为空，请检查发布器配置: " + publisher.publisherName());
        }
        return rendered;
    }

    private String resolvePlaceholder(String placeholder,
                                      ResolvedPublisherDefinition publisher,
                                      String messageKey,
                                      Object payload) {
        return switch (placeholder) {
            case "publisherName" -> publisher.publisherName();
            case "sourceSystem" -> publisher.sourceSystem();
            case "type" -> publisher.type();
            case "subtype" -> publisher.subtype();
            case "messageKey" -> messageKey;
            default -> {
                if (placeholder.startsWith("payload.")) {
                    yield resolvePayloadPath(payload, placeholder.substring("payload.".length()), publisher.publisherName());
                }
                throw new ReliableMessageConfigurationException(
                        "businessDigestTemplate 包含未知占位符 {" + placeholder + "}，发布器: " + publisher.publisherName());
            }
        };
    }

    private String resolvePayloadPath(Object payload, String path, String publisherName) {
        if (payload == null) {
            throw new ReliableMessageConfigurationException(
                    "businessDigestTemplate 试图读取 payload." + path + "，但当前 payload 为空: " + publisherName);
        }
        JsonNode current = objectMapper.valueToTree(payload);
        for (String segment : path.split("\\.")) {
            current = current.path(segment);
            if (current.isMissingNode() || current.isNull()) {
                throw new ReliableMessageConfigurationException(
                        "businessDigestTemplate 未找到 payload." + path + "，发布器: " + publisherName);
            }
        }
        if (current.isValueNode()) {
            return current.asText();
        }
        return current.toString();
    }

    private String canonicalPayload(Object payload) {
        try {
            return objectMapper.writeValueAsString(normalizePayloadNode(objectMapper.valueToTree(payload)));
        } catch (Exception exception) {
            throw new IllegalStateException("生成 payload 规范化指纹失败", exception);
        }
    }

    private Object normalizePayloadNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            Map<String, Object> normalized = new TreeMap<>();
            node.fields().forEachRemaining(entry -> normalized.put(entry.getKey(), normalizePayloadNode(entry.getValue())));
            return normalized;
        }
        if (node.isArray()) {
            List<Object> normalized = new ArrayList<>();
            node.forEach(child -> normalized.add(normalizePayloadNode(child)));
            return normalized;
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isTextual()) {
            return node.textValue();
        }
        return node.toString();
    }

    private String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                builder.append(String.format("%02x", current));
            }
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("生成 businessDigest 失败", exception);
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private void warnMissingTemplateIfNecessary(ResolvedPublisherDefinition publisher) {
        if (!WARNED_PUBLISHERS.add(publisher.publisherName())) {
            return;
        }
        LOGGER.warn("逻辑发布器未显式配置 businessDigestTemplate，将退回到默认兜底策略。"
                + "publisherName=" + publisher.publisherName()
                + ", type=" + publisher.type()
                + ", subtype=" + publisher.subtype()
                + "。如果业务存在相同 messageKey/payload 仍代表不同合法消息的场景，请尽快补齐模板。");
    }
}
