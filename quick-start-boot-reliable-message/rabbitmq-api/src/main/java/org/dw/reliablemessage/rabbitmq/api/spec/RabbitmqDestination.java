package org.dw.reliablemessage.rabbitmq.api.spec;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RabbitMQ destination 编解码工具。
 * <p>
 * 当前公共消息模型只有统一的 {@code topic} 字段，这里通过 provider-specific
 * synthetic topic 形式把 RabbitMQ 的 exchange / routingKey / queue / bindingKey
 * 编码进去，避免提前扩大 core 层模型。
 */
public record RabbitmqDestination(
        String exchange,
        String routingKey,
        String queue,
        String bindingKey
) {

    private static final String PREFIX = "rabbitmq://destination";

    public String toTopic() {
        Map<String, String> parts = new LinkedHashMap<>();
        if (!text(exchange).isBlank()) {
            parts.put("exchange", exchange);
        }
        if (!text(routingKey).isBlank()) {
            parts.put("routingKey", routingKey);
        }
        if (!text(queue).isBlank()) {
            parts.put("queue", queue);
        }
        if (!text(bindingKey).isBlank()) {
            parts.put("bindingKey", bindingKey);
        }
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("RabbitMQ destination 至少需要一个有效字段");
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

    public static RabbitmqDestination parse(String topic) {
        String text = text(topic);
        if (!text.startsWith(PREFIX)) {
            throw new IllegalArgumentException("非法 RabbitMQ synthetic topic: " + text);
        }
        int queryIndex = text.indexOf('?');
        if (queryIndex < 0 || queryIndex >= text.length() - 1) {
            throw new IllegalArgumentException("RabbitMQ synthetic topic 缺少 query 参数: " + text);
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
        return new RabbitmqDestination(
                text(values.get("exchange")),
                text(values.get("routingKey")),
                text(values.get("queue")),
                text(values.get("bindingKey"))
        );
    }

    public RabbitmqDestination requireProducerDestination() {
        if (exchange.isBlank() && routingKey.isBlank()) {
            throw new IllegalArgumentException("RabbitMQ producer destination 至少需要 exchange 或 routingKey");
        }
        return this;
    }

    public RabbitmqDestination requireConsumerDestination() {
        if (queue.isBlank()) {
            throw new IllegalArgumentException("RabbitMQ consumer destination 缺少 queue");
        }
        return this;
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
