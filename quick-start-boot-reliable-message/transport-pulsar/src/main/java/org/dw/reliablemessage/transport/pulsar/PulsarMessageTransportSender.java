package org.dw.reliablemessage.transport.pulsar;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.pulsar.client.api.Producer;
import org.apache.pulsar.client.api.Schema;
import org.apache.pulsar.client.api.TypedMessageBuilder;
import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.pulsar.api.hook.PulsarProducerBuilderAccess;
import org.dw.reliablemessage.pulsar.api.hook.PulsarProducerBuilderHook;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.pulsar.core.ProducerBuilderCustomizer;
import org.springframework.pulsar.core.PulsarProducerFactory;

/**
 * Pulsar 发送实现。
 */
public class PulsarMessageTransportSender implements MessageTransportSender, DisposableBean {

    private static final Pattern PARTITION_SUFFIX = Pattern.compile(".*-partition-(\\d+)$");

    private final PulsarProducerFactory<String> producerFactory;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final List<PulsarProducerBuilderHook> hooks;
    private final ConcurrentMap<String, Producer<String>> producerCache = new ConcurrentHashMap<>();
    private final ReliableMessageTraceContextBridge traceContextBridge;

    public PulsarMessageTransportSender(PulsarProducerFactory<String> producerFactory,
                                        ReliableMessageDigestGenerator digestGenerator,
                                        List<PulsarProducerBuilderHook> hooks,
                                        ReliableMessageTraceContextBridge traceContextBridge) {
        this.producerFactory = producerFactory;
        this.digestGenerator = digestGenerator;
        this.hooks = hooks;
        this.traceContextBridge = traceContextBridge == null ? ReliableMessageTraceContextBridge.NO_OP : traceContextBridge;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.PULSAR;
    }

    @Override
    public java.util.concurrent.CompletableFuture<TransportSendResult> send(ReliableMessage<?> message) {
        String payload = digestGenerator.serialize(message);
        String key = message.getMessageKey() == null ? message.getHeader().messageId() : message.getMessageKey();
        Producer<String> producer = createProducer(message.getTopic());
        TypedMessageBuilder<String> builder = producer.newMessage()
                .key(key)
                .value(payload);
        Map<String, String> effectiveProperties = new java.util.LinkedHashMap<>();
        if (PulsarSendContextHolder.get() != null && PulsarSendContextHolder.get().properties() != null) {
            effectiveProperties.putAll(PulsarSendContextHolder.get().properties());
        }
        effectiveProperties.putAll(traceContextBridge.captureCurrentContext());
        applyProperties(builder, effectiveProperties);
        builder.property(ReliableMessageAttributeKeys.TYPE.name(), message.getType());
        builder.property(ReliableMessageAttributeKeys.SUBTYPE.name(), message.getSubtype());
        builder.property(ReliableMessageAttributeKeys.DIGEST.name(), message.getDigest());
        builder.property(ReliableMessageAttributeKeys.MESSAGE_ID.name(), message.getHeader() == null ? "" : message.getHeader().messageId());
        builder.property(ReliableMessageAttributeKeys.MESSAGE_KEY.name(), key);
        return builder.sendAsync()
                .toCompletableFuture()
                .thenApply(messageId -> new TransportSendResult(
                        message.getTopic(),
                        resolvePartition(message.getTopic(), messageId),
                        null
                ));
    }

    private Producer<String> createProducer(String topic) {
        return producerCache.computeIfAbsent(topic, this::buildProducer);
    }

    private Producer<String> buildProducer(String topic) {
        List<ProducerBuilderCustomizer<String>> customizers = hooks.stream()
                .<ProducerBuilderCustomizer<String>>map(hook -> builder ->
                        hook.customize(new DefaultPulsarProducerBuilderAccess(builder, topic)))
                .collect(Collectors.toList());
        // Hook 允许补充横切能力，但不能改写框架已经确定的 destination。
        customizers.add(builder -> builder.topic(topic));
        return producerFactory.createProducer(Schema.STRING, topic, null, customizers);
    }

    private void applyProperties(TypedMessageBuilder<String> builder, Map<String, String> properties) {
        if (properties == null || properties.isEmpty()) {
            return;
        }
        properties.forEach((name, value) -> builder.property(name, value == null ? "" : value));
    }

    private Integer resolvePartition(String topic, org.apache.pulsar.client.api.MessageId messageId) {
        Integer partition = invokeIntegerAccessor(messageId, "getPartitionIndex");
        if (partition != null && partition >= 0) {
            return partition;
        }
        String ownerTopic = invokeStringAccessor(messageId, "getOwnerTopic");
        if (ownerTopic == null || ownerTopic.isBlank()) {
            ownerTopic = invokeStringAccessor(messageId, "getTopicPartitionName");
        }
        if (ownerTopic != null && !ownerTopic.isBlank()) {
            return parsePartition(ownerTopic);
        }
        return parsePartition(topic);
    }

    private Integer parsePartition(String topic) {
        Matcher matcher = PARTITION_SUFFIX.matcher(topic);
        if (matcher.matches()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 0;
    }

    private Integer invokeIntegerAccessor(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            Object value = target.getClass().getMethod(methodName).invoke(target);
            return value instanceof Integer integer ? integer : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private String invokeStringAccessor(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            Object value = target.getClass().getMethod(methodName).invoke(target);
            return value instanceof String text ? text : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @Override
    public void destroy() {
        producerCache.values().forEach(producer -> {
            try {
                producer.close();
            } catch (Exception ignored) {
                // 销毁阶段只做资源兜底，不把关闭异常再向外传播。
            }
        });
        producerCache.clear();
    }

    private record DefaultPulsarProducerBuilderAccess(
            org.apache.pulsar.client.api.ProducerBuilder<String> builder,
            String topic
    ) implements PulsarProducerBuilderAccess {
    }
}
