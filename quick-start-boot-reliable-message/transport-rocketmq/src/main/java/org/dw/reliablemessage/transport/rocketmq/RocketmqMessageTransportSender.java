package org.dw.reliablemessage.transport.rocketmq;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.MessageQueueSelector;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqProducerMessageHook;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqDestination;

/**
 * RocketMQ 发送实现。
 */
public class RocketmqMessageTransportSender implements MessageTransportSender {

    private static final MessageQueueSelector HASH_SELECTOR = (messageQueues, message, arg) -> {
        if (messageQueues == null || messageQueues.isEmpty()) {
            throw new IllegalStateException("RocketMQ 未获取到可用 message queue");
        }
        int index = Math.floorMod(String.valueOf(arg).hashCode(), messageQueues.size());
        return messageQueues.get(index);
    };

    private final RocketMQTemplate rocketMQTemplate;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final List<RocketmqProducerMessageHook> hooks;
    private final ReliableMessageTraceContextBridge traceContextBridge;

    public RocketmqMessageTransportSender(RocketMQTemplate rocketMQTemplate,
                                          ReliableMessageDigestGenerator digestGenerator,
                                          List<RocketmqProducerMessageHook> hooks,
                                          ReliableMessageTraceContextBridge traceContextBridge) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.digestGenerator = digestGenerator;
        this.hooks = hooks;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP : traceContextBridge;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.ROCKETMQ;
    }

    @Override
    public CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
        RocketmqDestination destination = RocketmqDestination.parse(message.getTopic());
        Map<String, String> effectiveProperties = resolveEffectiveProperties();
        Message rocketMessage = buildMessage(message, destination, effectiveProperties);
        String originalTopic = rocketMessage.getTopic();
        String originalTags = rocketMessage.getTags();
        String originalKeys = rocketMessage.getKeys();
        byte[] originalBody = rocketMessage.getBody();
        for (RocketmqProducerMessageHook hook : hooks) {
            hook.customize(rocketMessage, message);
        }
        validateMessageInvariants(rocketMessage, originalTopic, originalTags, originalKeys, originalBody);
        restoreFrameworkProperties(rocketMessage, message, effectiveProperties);
        DefaultMQProducer producer = rocketMQTemplate.getProducer();
        if (producer == null) {
            throw new IllegalStateException("RocketMQTemplate 未暴露底层 DefaultMQProducer");
        }
        CompletableFuture<TransportSendResult> future = new CompletableFuture<>();
        SendCallback callback = new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                future.complete(new TransportSendResult(
                        message.getTopic(),
                        sendResult.getMessageQueue() == null ? null : sendResult.getMessageQueue().getQueueId(),
                        sendResult.getQueueOffset()
                ));
            }

            @Override
            public void onException(Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        };
        try {
            if (!destination.messageGroup().isBlank()) {
                producer.send(rocketMessage, HASH_SELECTOR, destination.messageGroup(), callback);
            } else {
                producer.send(rocketMessage, callback);
            }
        } catch (Exception exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    private Message buildMessage(ReliableMessage<?> reliableMessage,
                                 RocketmqDestination destination,
                                 Map<String, String> effectiveProperties) {
        String payload = digestGenerator.serialize(reliableMessage);
        Message message = new Message(
                destination.topic(),
                destination.tag().isBlank() ? null : destination.tag(),
                reliableMessage.getMessageKey(),
                payload.getBytes(StandardCharsets.UTF_8)
        );
        applyFrameworkProperties(message, reliableMessage);
        effectiveProperties.forEach((name, value) -> {
            if (name == null || name.isBlank() || value == null || value.isBlank()) {
                return;
            }
            message.putUserProperty(name, value);
        });
        return message;
    }

    private Map<String, String> resolveEffectiveProperties() {
        Map<String, String> effectiveProperties = new LinkedHashMap<>();
        RocketmqSendContextHolder.RocketmqSendContext context = RocketmqSendContextHolder.get();
        if (context != null && context.properties() != null) {
            effectiveProperties.putAll(context.properties());
        }
        effectiveProperties.putAll(traceContextBridge.captureCurrentContext());
        return effectiveProperties;
    }

    private void restoreFrameworkProperties(Message message,
                                            ReliableMessage<?> reliableMessage,
                                            Map<String, String> effectiveProperties) {
        applyFrameworkProperties(message, reliableMessage);
        effectiveProperties.forEach((name, value) -> {
            if (name == null || name.isBlank() || value == null || value.isBlank()) {
                return;
            }
            message.putUserProperty(name, value);
        });
    }

    private void applyFrameworkProperties(Message message,
                                          ReliableMessage<?> reliableMessage) {
        putFrameworkProperty(message, ReliableMessageAttributeKeys.TYPE.name(), reliableMessage.getType());
        putFrameworkProperty(message, ReliableMessageAttributeKeys.SUBTYPE.name(), reliableMessage.getSubtype());
        putFrameworkProperty(message, ReliableMessageAttributeKeys.DIGEST.name(), reliableMessage.getDigest());
        putFrameworkProperty(message, ReliableMessageAttributeKeys.MESSAGE_ID.name(),
                reliableMessage.getHeader() == null ? "" : reliableMessage.getHeader().messageId());
        putFrameworkProperty(message, ReliableMessageAttributeKeys.MESSAGE_KEY.name(), reliableMessage.getMessageKey());
    }

    private void putFrameworkProperty(Message message,
                                      String name,
                                      String value) {
        if (name == null || name.isBlank() || value == null || value.isBlank()) {
            return;
        }
        message.putUserProperty(name, value);
    }

    private void validateMessageInvariants(Message message,
                                           String originalTopic,
                                           String originalTags,
                                           String originalKeys,
                                           byte[] originalBody) {
        if (!originalTopic.equals(message.getTopic())) {
            throw new IllegalStateException("RocketmqProducerMessageHook 不允许修改 topic");
        }
        if (!java.util.Objects.equals(originalTags, message.getTags())) {
            throw new IllegalStateException("RocketmqProducerMessageHook 不允许修改 tag");
        }
        if (!java.util.Objects.equals(originalKeys, message.getKeys())) {
            throw new IllegalStateException("RocketmqProducerMessageHook 不允许修改 messageKey");
        }
        if (!java.util.Arrays.equals(originalBody, message.getBody())) {
            throw new IllegalStateException("RocketmqProducerMessageHook 不允许修改 payload");
        }
    }
}
