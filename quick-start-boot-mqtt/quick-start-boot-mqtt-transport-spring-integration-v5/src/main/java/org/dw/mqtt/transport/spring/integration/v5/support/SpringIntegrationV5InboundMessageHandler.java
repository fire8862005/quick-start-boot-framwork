package org.dw.mqtt.transport.spring.integration.v5.support;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.support.MessageBuilder;

/**
 * MQTT v5 入站报文桥接处理器。
 * <p>
 * 和 v3 版本一样，这里负责把 Spring Integration 的 Message 规范化成统一 envelope，
 * 让后续 dispatch 链路不感知 Spring Integration 的头部模型差异。
 */
public class SpringIntegrationV5InboundMessageHandler implements MessageHandler {

    private final String clientId;
    private final InboundDispatchService inboundDispatchService;

    public SpringIntegrationV5InboundMessageHandler(String clientId, InboundDispatchService inboundDispatchService) {
        this.clientId = clientId;
        this.inboundDispatchService = inboundDispatchService;
    }

    @Override
    public void handleMessage(Message<?> message) {
        inboundDispatchService.dispatch(toEnvelope(clientId, message));
    }

    /**
     * 将 Spring Message 映射为统一入站报文。
     */
    public static MqttInboundEnvelope toEnvelope(String clientId, Message<?> message) {
        return new MqttInboundEnvelope(
                clientId,
                headerAsString(message, MqttHeaders.RECEIVED_TOPIC, MqttHeaders.TOPIC),
                extractPayload(message.getPayload()),
                headerAsInt(message, MqttHeaders.RECEIVED_QOS, MqttHeaders.QOS, 0),
                headerAsBoolean(message, MqttHeaders.RECEIVED_RETAINED, MqttHeaders.RETAINED, false),
                headerAsInt(message, MqttHeaders.ID, null, 0),
                Instant.now(),
                extractProperties(message));
    }

    /**
     * 将统一出站报文映射为 Spring Integration 可处理的消息。
     */
    public static Message<byte[]> toMessage(MqttOutboundEnvelope envelope) {
        MessageBuilder<byte[]> builder = MessageBuilder.withPayload(envelope.payload())
                .setHeader(MqttHeaders.TOPIC, envelope.topic())
                .setHeader(MqttHeaders.QOS, envelope.qos())
                .setHeader(MqttHeaders.RETAINED, envelope.retained());
        envelope.properties().forEach(builder::setHeader);
        return builder.build();
    }

    private static Map<String, Object> extractProperties(Message<?> message) {
        Map<String, Object> properties = new LinkedHashMap<>();
        message.getHeaders().forEach((key, value) -> {
            if (shouldSkipHeader(key)) {
                return;
            }
            properties.put(key, value);
        });
        return properties;
    }

    private static boolean shouldSkipHeader(String key) {
        // 与 v3 保持同一套过滤规则，避免同一业务在不同 transport 下看到的 properties 结构不一致。
        return MessageHeaders.ID.equals(key)
                || MessageHeaders.TIMESTAMP.equals(key)
                || MqttHeaders.TOPIC.equals(key)
                || MqttHeaders.RECEIVED_TOPIC.equals(key)
                || MqttHeaders.QOS.equals(key)
                || MqttHeaders.RECEIVED_QOS.equals(key)
                || MqttHeaders.RETAINED.equals(key)
                || MqttHeaders.RECEIVED_RETAINED.equals(key)
                || MqttHeaders.ID.equals(key);
    }

    private static String headerAsString(Message<?> message, String primaryKey, String fallbackKey) {
        Object value = message.getHeaders().get(primaryKey);
        if (value == null && fallbackKey != null) {
            value = message.getHeaders().get(fallbackKey);
        }
        if (value instanceof String stringValue && !stringValue.isBlank()) {
            return stringValue;
        }
        throw new IllegalArgumentException("MQTT 入站消息缺少 topic 头");
    }

    private static int headerAsInt(Message<?> message, String primaryKey, String fallbackKey, int defaultValue) {
        Object value = message.getHeaders().get(primaryKey);
        if (value == null && fallbackKey != null) {
            value = message.getHeaders().get(fallbackKey);
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return defaultValue;
    }

    private static boolean headerAsBoolean(Message<?> message, String primaryKey, String fallbackKey, boolean defaultValue) {
        Object value = message.getHeaders().get(primaryKey);
        if (value == null && fallbackKey != null) {
            value = message.getHeaders().get(fallbackKey);
        }
        if (value instanceof Boolean booleanValue) {
            return booleanValue;
        }
        return defaultValue;
    }

    private static byte[] extractPayload(Object payload) {
        if (payload instanceof byte[] bytes) {
            return bytes;
        }
        if (payload instanceof String stringValue) {
            return stringValue.getBytes(StandardCharsets.UTF_8);
        }
        return String.valueOf(payload).getBytes(StandardCharsets.UTF_8);
    }
}
