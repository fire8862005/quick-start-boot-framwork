package org.dw.reliablemessage.transport.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.dw.reliablemessage.api.attribute.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.kafka.api.hook.KafkaConsumerContainerHook;
import org.dw.reliablemessage.kafka.api.hook.KafkaProducerRecordHook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.support.SendResult;

/**
 * Kafka Hook 测试。
 */
class KafkaTransportHookTest {

    @Test
    void shouldApplyProducerRecordCustomizer() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaProducerRecordHook hook = (record, message) -> {
            record.headers().add("x-custom", "yes".getBytes(StandardCharsets.UTF_8));
        };
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(hook),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(new String(recordCaptor.getValue().headers().lastHeader("x-custom").value(), StandardCharsets.UTF_8))
                .isEqualTo("yes");
    }

    @Test
    void shouldApplyHeadersFromKafkaSendContext() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        KafkaSendContextHolder.set(new KafkaSendContextHolder.KafkaSendContext(3, Map.of("x-spec", "header")));
        try {
            sender.send(message);
        } finally {
            KafkaSendContextHolder.clear();
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(recordCaptor.getValue().partition()).isEqualTo(3);
        assertThat(new String(recordCaptor.getValue().headers().lastHeader("x-spec").value(), StandardCharsets.UTF_8))
                .isEqualTo("header");
        assertThat(new String(recordCaptor.getValue().headers().lastHeader(ReliableMessageAttributeKeys.DIGEST.name()).value(), StandardCharsets.UTF_8))
                .isEqualTo("digest-a");
    }

    @Test
    void shouldTranslateNullKafkaSendContextHeaderValueToEmptyString() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        KafkaSendContextHolder.set(new KafkaSendContextHolder.KafkaSendContext(null, java.util.Collections.singletonMap("x-nullable", null)));
        try {
            sender.send(message);
        } finally {
            KafkaSendContextHolder.clear();
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(new String(recordCaptor.getValue().headers().lastHeader("x-nullable").value(), StandardCharsets.UTF_8))
                .isEmpty();
    }

    @Test
    void shouldWriteTraceContextHeadersIntoKafkaRecord() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        ReliableMessageTraceContextBridge traceContextBridge = new ReliableMessageTraceContextBridge() {
            @Override
            public Map<String, String> captureCurrentContext() {
                return Map.of(
                        ReliableMessageTraceLogKeys.TRACE_PARENT, "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01",
                        ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=test"
                );
            }
        };
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(),
                traceContextBridge
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(new String(recordCaptor.getValue().headers().lastHeader(ReliableMessageTraceLogKeys.TRACE_PARENT).value(),
                StandardCharsets.UTF_8)).isEqualTo("00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01");
        assertThat(new String(recordCaptor.getValue().headers().lastHeader(ReliableMessageTraceLogKeys.TRACE_STATE).value(),
                StandardCharsets.UTF_8)).isEqualTo("vendor=test");
    }

    @Test
    void shouldUseExplicitPartitionWhenKafkaSendContextPresent() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        KafkaSendContextHolder.set(new KafkaSendContextHolder.KafkaSendContext(3, Map.of()));
        try {
            sender.send(message);
        } finally {
            KafkaSendContextHolder.clear();
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(recordCaptor.getValue().partition()).isEqualTo(3);
    }

    @Test
    void shouldRestoreFrameworkHeadersAfterCustomizer() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of((record, message) -> record.headers().add(ReliableMessageAttributeKeys.DIGEST.name(), "tampered".getBytes(StandardCharsets.UTF_8))),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());
        assertThat(new String(recordCaptor.getValue().headers().lastHeader(ReliableMessageAttributeKeys.DIGEST.name()).value(), StandardCharsets.UTF_8))
                .isEqualTo("digest-a");
    }

    @Test
    void shouldRejectProducerHookThatChangesTopic() {
        assertThatThrownBy(() -> sendWithProducerHook((record, message) ->
                org.springframework.test.util.ReflectionTestUtils.setField(record, "topic", "changed-topic")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("topic");
    }

    @Test
    void shouldRejectProducerHookThatChangesPartition() {
        assertThatThrownBy(() -> sendWithProducerHook((record, message) ->
                org.springframework.test.util.ReflectionTestUtils.setField(record, "partition", 9)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("partition");
    }

    @Test
    void shouldRejectProducerHookThatChangesKey() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of((record, message) -> org.springframework.test.util.ReflectionTestUtils.setField(record, "key", "changed-key")),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        assertThatThrownBy(() -> sender.send(message))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("key");
    }

    @Test
    void shouldRejectProducerHookThatChangesPayload() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of((record, message) -> org.springframework.test.util.ReflectionTestUtils.setField(record, "value", "{\"changed\":true}")),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        assertThatThrownBy(() -> sender.send(message))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("payload");
    }

    @Test
    void shouldApplyConsumerContainerCustomizer() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory = mock(ConsumerFactory.class);
        KafkaConsumerContainerHook hook = (container, definition) -> container.setBeanName("custom-" + definition.getId());
        KafkaMessageTransportConsumerBinder binder = new KafkaMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(100),
                List.of(hook)
        );
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
                .id("listener-a")
                .topic("topic-a")
                .group("group-a")
                .concurrency(1)
                .timeout(Duration.ofSeconds(5))
                .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, message -> {
        })));

        List<org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle> handles = binder.bind(
                registry,
                mock(MessageTransportBatchListener.class),
                mock(TransportConsumerRebalanceListener.class)
        );

        assertThat(handles).hasSize(1);
        Object container = org.springframework.test.util.ReflectionTestUtils.getField(handles.get(0), "container");
        assertThat(container).isInstanceOf(ConcurrentMessageListenerContainer.class);
        assertThat(((ConcurrentMessageListenerContainer<?, ?>) container).getBeanName()).isEqualTo("custom-listener-a");
    }

    @Test
    void shouldRejectConsumerCustomizerThatChangesFrameworkGroup() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory = mock(ConsumerFactory.class);
        KafkaConsumerContainerHook hook = (container, definition) ->
                container.getContainerProperties().setGroupId("changed-group");
        KafkaMessageTransportConsumerBinder binder = new KafkaMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(100),
                List.of(hook)
        );
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
                .id("listener-a")
                .topic("topic-a")
                .group("group-a")
                .concurrency(1)
                .timeout(Duration.ofSeconds(5))
                .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, message -> {
        })));

        assertThatThrownBy(() -> binder.bind(
                registry,
                mock(MessageTransportBatchListener.class),
                mock(TransportConsumerRebalanceListener.class)
        )).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("group");
    }

    @Test
    void shouldRejectConsumerHookThatChangesClientIdPrefix() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory = mock(ConsumerFactory.class);
        KafkaConsumerContainerHook hook = (container, definition) ->
                container.getContainerProperties().setClientId("changed-client");
        KafkaMessageTransportConsumerBinder binder = new KafkaMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(100),
                List.of(hook)
        );
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
                .id("listener-a")
                .topic("topic-a")
                .group("group-a")
                .clientIdPrefix("client-a")
                .concurrency(1)
                .timeout(Duration.ofSeconds(5))
                .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, message -> {
        })));

        assertThatThrownBy(() -> binder.bind(
                registry,
                mock(MessageTransportBatchListener.class),
                mock(TransportConsumerRebalanceListener.class)
        )).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("clientIdPrefix");
    }

    @Test
    void shouldRejectConsumerHookThatChangesConcurrency() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<String, String> consumerFactory = mock(ConsumerFactory.class);
        KafkaConsumerContainerHook hook = (container, definition) -> container.setConcurrency(2);
        KafkaMessageTransportConsumerBinder binder = new KafkaMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(100),
                List.of(hook)
        );
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
                .id("listener-a")
                .topic("topic-a")
                .group("group-a")
                .concurrency(1)
                .timeout(Duration.ofSeconds(5))
                .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, message -> {
        })));

        assertThatThrownBy(() -> binder.bind(
                registry,
                mock(MessageTransportBatchListener.class),
                mock(TransportConsumerRebalanceListener.class)
        )).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("concurrency");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldMapKafkaHeadersIntoTransportAttributes() {
        KafkaMessageTransportConsumerBinder binder = new KafkaMessageTransportConsumerBinder(
                mock(ConsumerFactory.class),
                Duration.ofMillis(100),
                List.of()
        );
        ConsumerRecord<String, String> record = new ConsumerRecord<>("topic-a", 2, 9L, "key-a", "{\"demo\":true}");
        RecordHeaders headers = new RecordHeaders();
        headers.add(ReliableMessageTraceLogKeys.TRACE_PARENT,
                "00-11111111111111111111111111111111-2222222222222222-01".getBytes(StandardCharsets.UTF_8));
        headers.add(ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=kafka".getBytes(StandardCharsets.UTF_8));
        headers.add(ReliableMessageAttributeKeys.DIGEST.name(), "digest-a".getBytes(StandardCharsets.UTF_8));
        headers.forEach(header -> record.headers().add(header));

        List<TransportMessageRecord> records = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                binder,
                "mapRecords",
                List.of(record)
        );

        assertThat(records).hasSize(1);
        assertThat(records.get(0).attributes())
                .containsEntry(ReliableMessageTraceLogKeys.TRACE_PARENT,
                        "00-11111111111111111111111111111111-2222222222222222-01")
                .containsEntry(ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=kafka")
                .containsEntry(ReliableMessageAttributeKeys.DIGEST.name(), "digest-a");
    }

    private void sendWithProducerHook(KafkaProducerRecordHook hook) {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        KafkaMessageTransportSender sender = new KafkaMessageTransportSender(
                kafkaTemplate,
                digestGenerator,
                List.of(hook),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");
        sender.send(message);
    }
}
