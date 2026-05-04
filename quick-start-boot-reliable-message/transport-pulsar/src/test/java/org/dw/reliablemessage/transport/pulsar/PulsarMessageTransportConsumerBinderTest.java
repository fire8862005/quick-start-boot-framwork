package org.dw.reliablemessage.transport.pulsar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.pulsar.client.api.Consumer;
import org.apache.pulsar.client.api.ConsumerBuilder;
import org.apache.pulsar.client.api.Message;
import org.apache.pulsar.client.api.MessageId;
import org.apache.pulsar.client.api.Schema;
import org.apache.pulsar.client.api.SubscriptionType;
import org.dw.reliablemessage.api.attribute.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.listener.ListenerMode;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.core.transport.TransportSeekableConsumer;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.pulsar.core.ConsumerBuilderCustomizer;
import org.springframework.pulsar.core.PulsarConsumerFactory;

/**
 * Pulsar consumer 绑定器测试。
 */
class PulsarMessageTransportConsumerBinderTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldApplySubscriptionTypeAndOverrideHookMutation() throws Exception {
        PulsarConsumerFactory<String> consumerFactory = mock(PulsarConsumerFactory.class);
        Consumer<String> consumer = mock(Consumer.class);
        ConsumerBuilder<String> consumerBuilder = mock(ConsumerBuilder.class);
        ArgumentCaptor<List<ConsumerBuilderCustomizer<String>>> customizersCaptor = ArgumentCaptor.forClass(List.class);
        when(consumerFactory.createConsumer(eq(Schema.STRING), anyList(), anyString(), eq(java.util.Map.of()), customizersCaptor.capture()))
                .thenReturn(consumer);
        when(consumer.receive(anyInt(), any(java.util.concurrent.TimeUnit.class))).thenReturn(null);
        when(consumerBuilder.topic(anyString())).thenReturn(consumerBuilder);
        when(consumerBuilder.subscriptionName(anyString())).thenReturn(consumerBuilder);
        when(consumerBuilder.subscriptionType(any(SubscriptionType.class))).thenReturn(consumerBuilder);
        PulsarMessageTransportConsumerBinder binder = new PulsarMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(50),
                List.of(access -> access.builder()
                        .topic("persistent://public/default/evil-topic")
                        .subscriptionName("evil-subscription")
                        .subscriptionType(SubscriptionType.Exclusive))
        );
        MessageTransportConsumerHandle handle = binder.bind(
                new ListenerRegistry(List.of(new RegisteredListener(sharedListenerDefinition(), message -> { }))),
                (listener, batch) -> { },
                new NoOpRebalanceListener()
        ).get(0);

        handle.start();
        handle.stop();

        List<ConsumerBuilderCustomizer<String>> customizers = customizersCaptor.getValue();
        customizers.forEach(customizer -> customizer.customize(consumerBuilder));
        InOrder inOrder = org.mockito.Mockito.inOrder(consumerBuilder);
        inOrder.verify(consumerBuilder).topic("persistent://public/default/evil-topic");
        inOrder.verify(consumerBuilder).subscriptionName("evil-subscription");
        inOrder.verify(consumerBuilder).subscriptionType(SubscriptionType.Exclusive);
        inOrder.verify(consumerBuilder).topic("persistent://public/default/demo-order-paid");
        inOrder.verify(consumerBuilder).subscriptionName("order-paid-sub");
        inOrder.verify(consumerBuilder).subscriptionType(SubscriptionType.Shared);
    }

    @Test
    void shouldMarkHandleAsStoppedWhenPollLoopFails() throws Exception {
        PulsarConsumerFactory<String> consumerFactory = mock(PulsarConsumerFactory.class);
        Consumer<String> consumer = mock(Consumer.class);
        when(consumerFactory.createConsumer(eq(Schema.STRING), anyList(), anyString(), eq(java.util.Map.of()), anyList()))
                .thenReturn(consumer);
        when(consumer.receive(anyInt(), any(java.util.concurrent.TimeUnit.class)))
                .thenThrow(new IllegalStateException("poll-failed"));
        PulsarMessageTransportConsumerBinder binder = new PulsarMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(50),
                List.of()
        );
        MessageTransportConsumerHandle handle = binder.bind(
                new ListenerRegistry(List.of(new RegisteredListener(sharedListenerDefinition(), message -> { }))),
                (listener, batch) -> { },
                new NoOpRebalanceListener()
        ).get(0);

        handle.start();
        waitUntilStopped(handle, Duration.ofSeconds(2));

        assertThat(handle.isRunning()).isFalse();
        verify(consumer, atLeastOnce()).close();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldMapPulsarPropertiesIntoTransportAttributes() throws Exception {
        PulsarConsumerFactory<String> consumerFactory = mock(PulsarConsumerFactory.class);
        Consumer<String> consumer = mock(Consumer.class);
        Message<String> message = mock(Message.class);
        MessageId messageId = mock(MessageId.class);
        when(consumerFactory.createConsumer(eq(Schema.STRING), anyList(), anyString(), eq(java.util.Map.of()), anyList()))
                .thenReturn(consumer);
        when(message.getTopicName()).thenReturn("persistent://public/default/demo-order-paid");
        when(message.getMessageId()).thenReturn(messageId);
        when(messageId.toByteArray()).thenReturn(new byte[]{1, 2, 3});
        when(message.getValue()).thenReturn("{\"demo\":true}");
        when(message.getProperties()).thenReturn(Map.of(
                ReliableMessageTraceLogKeys.TRACE_PARENT, "00-eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee-ffffffffffffffff-01",
                ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=pulsar",
                ReliableMessageAttributeKeys.DIGEST.name(), "digest-p"
        ));
        when(consumer.receive(anyInt(), any(TimeUnit.class))).thenReturn(message).thenAnswer(invocation -> {
            Thread.sleep(50L);
            return null;
        });
        PulsarMessageTransportConsumerBinder binder = new PulsarMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(20),
                List.of()
        );
        AtomicReference<TransportMessageRecord> recordRef = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        MessageTransportBatchListener batchListener = (listener, batch) -> {
            recordRef.set(batch.records().get(0));
            latch.countDown();
        };
        MessageTransportConsumerHandle handle = binder.bind(
                new ListenerRegistry(List.of(new RegisteredListener(sharedListenerDefinition(), rm -> { }))),
                batchListener,
                new NoOpRebalanceListener()
        ).get(0);

        handle.start();

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        handle.stop();
        assertThat(recordRef.get()).isNotNull();
        assertThat(recordRef.get().attributes())
                .containsEntry(ReliableMessageTraceLogKeys.TRACE_PARENT,
                        "00-eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee-ffffffffffffffff-01")
                .containsEntry(ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=pulsar")
                .containsEntry(ReliableMessageAttributeKeys.DIGEST.name(), "digest-p");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldKeepConsumerAliveForInflightAckWhenPaused() throws Exception {
        PulsarConsumerFactory<String> consumerFactory = mock(PulsarConsumerFactory.class);
        Consumer<String> consumer = mock(Consumer.class);
        Message<String> message = mock(Message.class);
        MessageId messageId = mock(MessageId.class);
        when(consumerFactory.createConsumer(eq(Schema.STRING), anyList(), anyString(), eq(java.util.Map.of()), anyList()))
                .thenReturn(consumer);
        when(message.getTopicName()).thenReturn("persistent://public/default/demo-order-paid");
        when(message.getMessageId()).thenReturn(messageId);
        when(messageId.toByteArray()).thenReturn(new byte[]{9, 9, 9});
        when(message.getValue()).thenReturn("{\"demo\":true}");
        when(message.getProperties()).thenReturn(Map.of());
        when(consumer.receive(anyInt(), any(TimeUnit.class))).thenReturn(message).thenAnswer(invocation -> {
            Thread.sleep(50L);
            return null;
        });
        PulsarMessageTransportConsumerBinder binder = new PulsarMessageTransportConsumerBinder(
                consumerFactory,
                Duration.ofMillis(20),
                List.of()
        );
        AtomicReference<TransportMessageBatch> batchRef = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        MessageTransportBatchListener batchListener = (listener, batch) -> {
            batchRef.set(batch);
            latch.countDown();
        };
        MessageTransportConsumerHandle handle = binder.bind(
                new ListenerRegistry(List.of(new RegisteredListener(sharedListenerDefinition(), rm -> { }))),
                batchListener,
                new NoOpRebalanceListener()
        ).get(0);

        handle.start();

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        handle.pause();

        assertThat(handle.isRunning()).isTrue();
        assertThat(handle.isPaused()).isTrue();
        verify(consumer, never()).close();
        batchRef.get().acknowledgment().acknowledgeAll();
        verify(consumer).acknowledge(message);

        handle.resume();

        assertThat(handle.isPaused()).isFalse();
        handle.stop();
        verify(consumer, atLeastOnce()).close();
    }

    private ListenerDefinition sharedListenerDefinition() {
        return ListenerDefinition.builder(ListenerMode.HANDLER_BEAN, "demoHandler", String.class)
                .id("demoListener")
                .topic("persistent://public/default/demo-order-paid")
                .group("order-paid-sub")
                .subscriptionType("SHARED")
                .concurrency(1)
                .timeout(Duration.ofSeconds(15))
                .build();
    }

    private void waitUntilStopped(MessageTransportConsumerHandle handle, Duration timeout) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (!handle.isRunning()) {
                return;
            }
            Thread.sleep(50L);
        }
        throw new AssertionError("Pulsar consumer handle 未在预期时间内停止");
    }

    private static final class NoOpRebalanceListener implements TransportConsumerRebalanceListener {

        @Override
        public void onPartitionsAssigned(TransportSeekableConsumer consumer,
                                         java.util.Collection<TransportTopicPartition> partitions,
                                         String groupId) {
        }

        @Override
        public void onPartitionsRevokedAfterCommit(TransportSeekableConsumer consumer,
                                                   java.util.Collection<TransportTopicPartition> partitions,
                                                   String groupId) {
        }
    }
}
