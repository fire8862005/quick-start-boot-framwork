package org.dw.mqtt.transport.spring.integration.v3.support;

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
 * MQTT v3 入站报文桥接处理器。
 * <p>
 * 作用是在 Spring Integration Message 和框架统一的 MqttInboundEnvelope / MqttOutboundEnvelope 之间做双向映射。
 */
public class SpringIntegrationV3InboundMessageHandler implements MessageHandler {

    private final String clientId;
    private final InboundDispatchService inboundDispatchService;

    public SpringIntegrationV3InboundMessageHandler(String clientId, InboundDispatchService inboundDispatchService) {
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
            // 除了 Spring / MQTT 框架保留头，其他头信息都透传给业务侧做诊断或扩展属性使用。
            properties.put(key, value);
        });
        return properties;
    }

    private static boolean shouldSkipHeader(String key) {
        // 这些头在统一 envelope 中已经有独立字段，不再重复塞进 properties。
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
        // 兜底转换保证 dispatch 链路总能拿到 byte[]，避免 payload 类型差异继续向后扩散。
        return String.valueOf(payload).getBytes(StandardCharsets.UTF_8);
    }
}
