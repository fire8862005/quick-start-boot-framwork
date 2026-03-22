package org.dw.reliablemessage.transport.pulsar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.apache.pulsar.client.api.MessageId;
import org.apache.pulsar.client.api.Producer;
import org.apache.pulsar.client.api.ProducerBuilder;
import org.apache.pulsar.client.api.TypedMessageBuilder;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.pulsar.core.ProducerBuilderCustomizer;
import org.springframework.pulsar.core.PulsarProducerFactory;

/**
 * Pulsar sender 测试。
 */
class PulsarMessageTransportSenderTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldReuseProducerForSameTopic() {
        PulsarProducerFactory<String> producerFactory = mock(PulsarProducerFactory.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        Producer<String> producer = mock(Producer.class);
        TypedMessageBuilder<String> builder = mock(TypedMessageBuilder.class);
        MessageId messageId = mock(MessageId.class);
        when(digestGenerator.serialize(org.mockito.ArgumentMatchers.any())).thenReturn("{\"payload\":\"ok\"}");
        when(producerFactory.createProducer(eq(org.apache.pulsar.client.api.Schema.STRING), anyString(), eq(null), anyList()))
                .thenReturn(producer);
        when(producer.newMessage()).thenReturn(builder);
        when(builder.key(anyString())).thenReturn(builder);
        when(builder.value(anyString())).thenReturn(builder);
        when(builder.property(anyString(), anyString())).thenReturn(builder);
        when(builder.sendAsync()).thenReturn(CompletableFuture.completedFuture(messageId));
        PulsarMessageTransportSender sender = new PulsarMessageTransportSender(
                producerFactory,
                digestGenerator,
                List.of(),
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> first = buildMessage("digest-1");
        ReliableMessage<String> second = buildMessage("digest-2");

        sender.send(first).join();
        sender.send(second).join();

        verify(producerFactory, times(1)).createProducer(eq(org.apache.pulsar.client.api.Schema.STRING),
                eq("persistent://public/default/demo-order-paid"), eq(null), anyList());
        assertThat(sender.send(first).join().topic()).isEqualTo("persistent://public/default/demo-order-paid");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldResolvePartitionFromMessageId() {
        PulsarProducerFactory<String> producerFactory = mock(PulsarProducerFactory.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        Producer<String> producer = mock(Producer.class);
        TypedMessageBuilder<String> builder = mock(TypedMessageBuilder.class);
        when(digestGenerator.serialize(any())).thenReturn("{\"payload\":\"ok\"}");
        when(producerFactory.createProducer(eq(org.apache.pulsar.client.api.Schema.STRING), anyString(), eq(null), anyList()))
                .thenReturn(producer);
        when(producer.newMessage()).thenReturn(builder);
        when(builder.key(anyString())).thenReturn(builder);
        when(builder.value(anyString())).thenReturn(builder);
        when(builder.property(anyString(), anyString())).thenReturn(builder);
        when(builder.sendAsync()).thenReturn(CompletableFuture.completedFuture(new PartitionAwareMessageId(3)));
        PulsarMessageTransportSender sender = new PulsarMessageTransportSender(
                producerFactory,
                digestGenerator,
                List.of(),
                ReliableMessageTraceContextBridge.NO_OP
        );

        org.dw.reliablemessage.core.transport.TransportSendResult sendResult = sender.send(buildMessage("digest-3")).join();

        assertThat(sendResult.partition()).isEqualTo(3);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldWriteTraceContextPropertiesIntoPulsarMessage() {
        PulsarProducerFactory<String> producerFactory = mock(PulsarProducerFactory.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        Producer<String> producer = mock(Producer.class);
        TypedMessageBuilder<String> builder = mock(TypedMessageBuilder.class);
        when(digestGenerator.serialize(any())).thenReturn("{\"payload\":\"ok\"}");
        when(producerFactory.createProducer(eq(org.apache.pulsar.client.api.Schema.STRING), anyString(), eq(null), anyList()))
                .thenReturn(producer);
        when(producer.newMessage()).thenReturn(builder);
        when(builder.key(anyString())).thenReturn(builder);
        when(builder.value(anyString())).thenReturn(builder);
        when(builder.property(anyString(), anyString())).thenReturn(builder);
        when(builder.sendAsync()).thenReturn(CompletableFuture.completedFuture(new PartitionAwareMessageId(1)));
        ReliableMessageTraceContextBridge traceContextBridge = new ReliableMessageTraceContextBridge() {
            @Override
            public Map<String, String> captureCurrentContext() {
                return Map.of(
                        ReliableMessageTraceLogKeys.TRACE_PARENT, "00-cccccccccccccccccccccccccccccccc-dddddddddddddddd-01",
                        ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=pulsar"
                );
            }
        };
        PulsarMessageTransportSender sender = new PulsarMessageTransportSender(
                producerFactory,
                digestGenerator,
                List.of(),
                traceContextBridge
        );

        sender.send(buildMessage("digest-trace")).join();

        verify(builder).property(ReliableMessageTraceLogKeys.TRACE_PARENT,
                "00-cccccccccccccccccccccccccccccccc-dddddddddddddddd-01");
        verify(builder).property(ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=pulsar");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldOverrideProducerHookTopicWithFrameworkTopic() {
        PulsarProducerFactory<String> producerFactory = mock(PulsarProducerFactory.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        Producer<String> producer = mock(Producer.class);
        TypedMessageBuilder<String> builder = mock(TypedMessageBuilder.class);
        ProducerBuilder<String> producerBuilder = mock(ProducerBuilder.class);
        ArgumentCaptor<List<ProducerBuilderCustomizer<String>>> customizersCaptor = ArgumentCaptor.forClass(List.class);
        when(digestGenerator.serialize(any())).thenReturn("{\"payload\":\"ok\"}");
        when(producerFactory.createProducer(eq(org.apache.pulsar.client.api.Schema.STRING), anyString(), eq(null), customizersCaptor.capture()))
                .thenReturn(producer);
        when(producer.newMessage()).thenReturn(builder);
        when(builder.key(anyString())).thenReturn(builder);
        when(builder.value(anyString())).thenReturn(builder);
        when(builder.property(anyString(), anyString())).thenReturn(builder);
        when(builder.sendAsync()).thenReturn(CompletableFuture.completedFuture(new PartitionAwareMessageId(0)));
        when(producerBuilder.topic(anyString())).thenReturn(producerBuilder);
        PulsarMessageTransportSender sender = new PulsarMessageTransportSender(
                producerFactory,
                digestGenerator,
                List.of(access -> access.builder().topic("persistent://public/default/evil-topic")),
                ReliableMessageTraceContextBridge.NO_OP
        );

        sender.send(buildMessage("digest-4")).join();

        List<ProducerBuilderCustomizer<String>> customizers = customizersCaptor.getValue();
        customizers.forEach(customizer -> customizer.customize(producerBuilder));
        InOrder inOrder = org.mockito.Mockito.inOrder(producerBuilder);
        inOrder.verify(producerBuilder).topic("persistent://public/default/evil-topic");
        inOrder.verify(producerBuilder).topic("persistent://public/default/demo-order-paid");
    }

    private ReliableMessage<String> buildMessage(String digest) {
        ReliableMessage<String> message = ReliableMessage.of(
                "persistent://public/default/demo-order-paid",
                "ORDER_PAID",
                "DEFAULT",
                "ORD-1",
                "payload"
        );
        message.setDigest(digest);
        message.setStatus(ReliableMessageStatus.READY);
        message.setHeader(new ReliableMessageHeader(
                "message-" + digest,
                "message-" + digest,
                "pulsar-sample",
                "127.0.0.1",
                Instant.now()
        ));
        return message;
    }

    private static final class PartitionAwareMessageId implements MessageId {

        private final int partitionIndex;

        private PartitionAwareMessageId(int partitionIndex) {
            this.partitionIndex = partitionIndex;
        }

        public int getPartitionIndex() {
            return partitionIndex;
        }

        @Override
        public byte[] toByteArray() {
            return new byte[0];
        }

        @Override
        public int compareTo(MessageId other) {
            return Integer.compare(partitionIndex, other == null ? -1 : 0);
        }
    }
}
