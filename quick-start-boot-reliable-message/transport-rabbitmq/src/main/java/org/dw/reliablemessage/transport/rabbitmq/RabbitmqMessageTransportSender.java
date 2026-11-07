package org.dw.reliablemessage.transport.rabbitmq;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqProducerMessageHook;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;

/**
 * RabbitMQ 发送实现。
 */
public class RabbitmqMessageTransportSender implements MessageTransportSender {

    private final RabbitTemplate rabbitTemplate;

    private final ReliableMessageDigestGenerator digestGenerator;

    private final List<RabbitmqProducerMessageHook> hooks;

    private final ReliableMessageTraceContextBridge traceContextBridge;

    public RabbitmqMessageTransportSender(RabbitTemplate rabbitTemplate, ReliableMessageDigestGenerator digestGenerator,
            List<RabbitmqProducerMessageHook> hooks, ReliableMessageTraceContextBridge traceContextBridge) {
        this.rabbitTemplate = rabbitTemplate;
        this.digestGenerator = digestGenerator;
        this.hooks = hooks;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP
                : traceContextBridge;
        org.springframework.amqp.rabbit.connection.ConnectionFactory connectionFactory = rabbitTemplate
            .getConnectionFactory();
        if (connectionFactory == null || !connectionFactory.isPublisherConfirms()
                || !connectionFactory.isPublisherReturns()) {
            throw new IllegalStateException("RabbitMQ 可靠发送要求同时启用 publisher confirms 与 publisher returns");
        }
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.RABBITMQ;
    }

    @Override
    public CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
        String payload = digestGenerator.serialize(message);
        RabbitmqDestination destination = RabbitmqDestination.parse(message.getTopic()).requireProducerDestination();
        Map<String, String> effectiveHeaders = resolveEffectiveHeaders();
        Message amqpMessage = buildMessage(message, payload, effectiveHeaders);
        byte[] originalBody = amqpMessage.getBody();
        for (RabbitmqProducerMessageHook hook : hooks) {
            hook.customize(amqpMessage, message);
        }
        validateMessageInvariants(amqpMessage, originalBody);
        restoreFrameworkProperties(amqpMessage, message, effectiveHeaders);
        if (!rabbitTemplate.isMandatoryFor(amqpMessage)) {
            return CompletableFuture.failedFuture(new IllegalStateException("RabbitMQ 可靠发送要求为消息启用 mandatory 发布"));
        }
        String correlationId = (message.getDigest() == null ? "reliable-message" : message.getDigest()) + "-"
                + java.util.UUID.randomUUID();
        CorrelationData correlationData = new CorrelationData(correlationId);
        try {
            rabbitTemplate.send(destination.exchange(), destination.routingKey(), amqpMessage, correlationData);
        }
        catch (Exception exception) {
            return CompletableFuture.failedFuture(exception);
        }
        return correlationData.getFuture().thenApply(confirm -> {
            if (!confirm.isAck()) {
                throw new CompletionException(
                        new IllegalStateException("RabbitMQ broker 拒绝消息: " + confirm.getReason()));
            }
            if (correlationData.getReturned() != null) {
                throw new CompletionException(new IllegalStateException(
                        "RabbitMQ 消息未路由到队列: " + correlationData.getReturned().getReplyText()));
            }
            return new TransportSendResult(message.getTopic(), null, null);
        });
    }

    private Message buildMessage(ReliableMessage<?> message, String payload, Map<String, String> effectiveHeaders) {
        MessageBuilder builder = MessageBuilder.withBody(payload.getBytes(StandardCharsets.UTF_8));
        applyFrameworkProperties(builder, message);
        effectiveHeaders.forEach(builder::setHeader);
        return builder.build();
    }

    private Map<String, String> resolveEffectiveHeaders() {
        Map<String, String> effectiveHeaders = new LinkedHashMap<>();
        RabbitmqSendContextHolder.RabbitmqSendContext context = RabbitmqSendContextHolder.get();
        if (context != null && context.headers() != null) {
            effectiveHeaders.putAll(context.headers());
        }
        effectiveHeaders.putAll(traceContextBridge.captureCurrentContext());
        return effectiveHeaders;
    }

    private void restoreFrameworkProperties(Message message, ReliableMessage<?> source,
            Map<String, String> effectiveHeaders) {
        MessageProperties properties = message.getMessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setMessageId(source.getHeader() == null ? null : source.getHeader().messageId());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        applyFrameworkHeaders(properties, source);
        effectiveHeaders.forEach(properties::setHeader);
    }

    private void applyFrameworkProperties(MessageBuilder builder, ReliableMessage<?> message) {
        builder.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        builder.setContentEncoding(StandardCharsets.UTF_8.name());
        builder.setMessageId(message.getHeader() == null ? null : message.getHeader().messageId());
        builder.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        applyFrameworkHeaders(builder, message);
    }

    private void applyFrameworkHeaders(MessageBuilder builder, ReliableMessage<?> message) {
        builder.setHeader(ReliableMessageAttributeKeys.TYPE.name(), message.getType());
        builder.setHeader(ReliableMessageAttributeKeys.SUBTYPE.name(), message.getSubtype());
        builder.setHeader(ReliableMessageAttributeKeys.DIGEST.name(), message.getDigest());
        builder.setHeader(ReliableMessageAttributeKeys.MESSAGE_ID.name(),
                message.getHeader() == null ? "" : message.getHeader().messageId());
        builder.setHeader(ReliableMessageAttributeKeys.MESSAGE_KEY.name(), message.getMessageKey());
    }

    private void applyFrameworkHeaders(MessageProperties properties, ReliableMessage<?> message) {
        properties.setHeader(ReliableMessageAttributeKeys.TYPE.name(), message.getType());
        properties.setHeader(ReliableMessageAttributeKeys.SUBTYPE.name(), message.getSubtype());
        properties.setHeader(ReliableMessageAttributeKeys.DIGEST.name(), message.getDigest());
        properties.setHeader(ReliableMessageAttributeKeys.MESSAGE_ID.name(),
                message.getHeader() == null ? "" : message.getHeader().messageId());
        properties.setHeader(ReliableMessageAttributeKeys.MESSAGE_KEY.name(), message.getMessageKey());
    }

    private void validateMessageInvariants(Message message, byte[] originalBody) {
        if (!java.util.Arrays.equals(originalBody, message.getBody())) {
            throw new IllegalStateException("RabbitmqProducerMessageHook 不允许修改 payload");
        }
    }

}
