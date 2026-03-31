package org.dw.reliablemessage.rocketmq.api.spec;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RocketMQ destination 编解码工具。
 */
public record RocketmqDestination(
        String topic,
        String tag,
        String messageGroup
) {

    private static final String PREFIX = "rocketmq://destination";

    public String toTopic() {
        if (text(topic).isBlank()) {
            throw new IllegalArgumentException("RocketMQ destination 缺少 topic");
        }
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("topic", topic);
        if (!text(tag).isBlank()) {
            parts.put("tag", tag);
        }
        if (!text(messageGroup).isBlank()) {
            parts.put("messageGroup", messageGroup);
        }
        StringBuilder builder = new StringBuilder(PREFIX);
        builder.append("?");
        boolean first = true;
        for (Map.Entry<String, String> entry : parts.entrySet()) {
            if (!first) {
                builder.append("&");
            }
            first = false;
            builder.append(encode(entry.getKey())).append("=").append(encode(entry.getValue()));
        }
        return builder.toString();
    }

    public static RocketmqDestination parse(String topic) {
        String text = text(topic);
        if (!text.startsWith(PREFIX)) {
            throw new IllegalArgumentException("非法 RocketMQ synthetic topic: " + text);
        }
        int queryIndex = text.indexOf('?');
        if (queryIndex < 0 || queryIndex >= text.length() - 1) {
            throw new IllegalArgumentException("RocketMQ synthetic topic 缺少 query 参数: " + text);
        }
        Map<String, String> values = new LinkedHashMap<>();
        String query = text.substring(queryIndex + 1);
        for (String pair : query.split("&")) {
            if (pair == null || pair.isBlank()) {
                continue;
            }
            int equalsIndex = pair.indexOf('=');
            String key = equalsIndex < 0 ? pair : pair.substring(0, equalsIndex);
            String value = equalsIndex < 0 ? "" : pair.substring(equalsIndex + 1);
            values.put(decode(key), decode(value));
        }
        return new RocketmqDestination(
                text(values.get("topic")),
                text(values.get("tag")),
                text(values.get("messageGroup"))
        );
    }

    public String selectorExpression() {
        return tag.isBlank() ? "*" : tag;
    }

    private static String encode(String value) {
        return URLEncoder.encode(text(value), StandardCharsets.UTF_8);
    }

    private static String decode(String value) {
        return URLDecoder.decode(text(value), StandardCharsets.UTF_8);
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }
}
