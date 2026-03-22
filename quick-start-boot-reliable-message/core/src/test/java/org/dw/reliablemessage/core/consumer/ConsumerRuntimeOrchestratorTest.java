package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportSeekableConsumer;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 消费运行时编排器测试。
 */
class ConsumerRuntimeOrchestratorTest {

    @Test
    void shouldSkipBusinessInvocationWhenMessageAlreadyConsumed() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            when(consumerStateStore.isConsumed("digest-duplicate", "topic-a", "group-a")).thenReturn(true);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-duplicate", TestPayload.class))
                    .thenReturn(buildMessage("topic-a", "digest-duplicate", new TestPayload("ORD-1", "duplicate")));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-1", "digest-duplicate", "message-1", "topic-a", 0, "group-a", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 2, digestGenerator, recordFactory);
            java.util.concurrent.atomic.AtomicBoolean invoked = new java.util.concurrent.atomic.AtomicBoolean(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "processRecord",
                    buildListener("listener-a", "topic-a", "group-a", message -> invoked.set(true)),
                    buildRecord("topic-a", 0L, "record-duplicate")
            );

            assertThat(invoked).isFalse();
            verify(consumerStateStore, never()).saveConsumerMessageRecord(any());
            verify(consumerStateStore).saveConsumerWorkRecord(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldCommitOffsetsByBatchBoundary() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            when(consumerStateStore.isConsumed(anyString(), anyString(), anyString())).thenReturn(false);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-1" -> buildMessage("topic-b", "digest-1", new TestPayload("ORD-1", "first"));
                case "record-2" -> buildMessage("topic-b", "digest-2", new TestPayload("ORD-2", "second"));
                case "record-3" -> buildMessage("topic-b", "digest-3", new TestPayload("ORD-3", "third"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenAnswer(invocation -> new ConsumerMessageRecord(
                            "msg-" + invocation.getArgument(4, Long.class),
                            "digest",
                            "message",
                            invocation.getArgument(1, String.class),
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, Long.class),
                            "KEY",
                            java.time.Instant.now()
                    ));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenAnswer(invocation -> new ConsumerWorkRecord(
                            "work-" + invocation.getArgument(4, Long.class),
                            "digest",
                            "message",
                            invocation.getArgument(1, String.class),
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, Long.class),
                            "TYPE",
                            "DEFAULT",
                            invocation.getArgument(7, String.class),
                            invocation.getArgument(8, String.class),
                            "{}",
                            java.time.Instant.now(),
                            1,
                            java.time.Instant.now()
                    ));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenAnswer(invocation -> new ConsumerOffsetRecord(
                            invocation.getArgument(0, String.class) + "-" + invocation.getArgument(1, Integer.class) + "-" + invocation.getArgument(2, String.class),
                            invocation.getArgument(0, String.class),
                            invocation.getArgument(1, Integer.class),
                            invocation.getArgument(2, String.class),
                            invocation.getArgument(3, Long.class),
                            invocation.getArgument(4, String.class),
                            java.time.Instant.now(),
                            java.time.Instant.now()
                    ));
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 2, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-b", "topic-b", "group-b", message -> {
                    }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-b", 0L, "record-1"),
                                    buildRecord("topic-b", 1L, "record-2"),
                                    buildRecord("topic-b", 2L, "record-3")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerOffsetRecord> offsetCaptor = ArgumentCaptor.forClass(ConsumerOffsetRecord.class);
                verify(consumerStateStore, org.mockito.Mockito.times(2)).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getAllValues())
                        .extracting(ConsumerOffsetRecord::offset)
                        .containsExactly(2L, 3L);
                assertThat(acknowledgment.indexes()).containsExactly(1);
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldInvokeBusinessHandlerOnDedicatedExecutor() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            when(consumerStateStore.isConsumed(anyString(), anyString(), anyString())).thenReturn(false);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-executor", TestPayload.class))
                    .thenReturn(buildMessage("topic-c", "digest-4", new TestPayload("ORD-4", "executor")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-4", "digest-4", "message-4", "topic-c", 0, "group-c", 0L, "ORD-4", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-4", "digest-4", "message-4", "topic-c", 0, "group-c", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenReturn(new ConsumerOffsetRecord("topic-c-0-group-c", "topic-c", 0, "group-c", 1L, null,
                            java.time.Instant.now(), java.time.Instant.now()));
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            AtomicReference<String> threadName = new AtomicReference<>();
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            acknowledgment.onAcknowledge(() -> {
                acknowledgment.ackThreadName().set(Thread.currentThread().getName());
            });

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-c", "topic-c", "group-c", message -> threadName.set(Thread.currentThread().getName())),
                    new TransportMessageBatch(List.of(buildRecord("topic-c", 0L, "record-executor")), acknowledgment)
            );

            awaitAssertion(() -> {
                assertThat(threadName.get()).isEqualTo("reliable-message-business-test");
                assertThat(threadName.get()).isNotEqualTo(Thread.currentThread().getName());
                assertThat(acknowledgment.ackThreadName().get()).isEqualTo(Thread.currentThread().getName());
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
                verify(consumerStateStore).saveConsumerMessageRecord(any());
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRestoreTraceScopeFromTransportAttributesBeforeHandling() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            when(consumerStateStore.isConsumed(anyString(), anyString(), anyString())).thenReturn(false);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-trace", TestPayload.class))
                    .thenReturn(buildMessage("topic-trace", "digest-trace", new TestPayload("ORD-T", "trace")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-trace", "digest-trace", "message-trace",
                            "topic-trace", 0, "group-trace", 0L, "ORD-T", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-trace", "digest-trace", "message-trace", "topic-trace", 0, "group-trace", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            RecordingTraceContextBridge traceContextBridge = new RecordingTraceContextBridge();
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    mock(MessageTransportConsumerBinder.class),
                    consumerStateStore,
                    digestGenerator,
                    recordFactory,
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofMillis(100),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    traceContextBridge
            );

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "processRecord",
                    buildListener("listener-trace", "topic-trace", "group-trace", message -> { }),
                    new TransportMessageRecord("topic-trace", 0, 0L, null, "record-trace", Map.of(
                            "traceparent", "00-1234567890abcdef1234567890abcdef-1234567890abcdef-01",
                            "tracestate", "vendor=consume"
                    ))
            );

            awaitAssertion(() -> assertThat(traceContextBridge.lastOpened())
                    .containsEntry("traceparent", "00-1234567890abcdef1234567890abcdef-1234567890abcdef-01")
                    .containsEntry("tracestate", "vendor=consume"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRestoreTraceScopeForAckCommittedEventPerRecord() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            when(consumerStateStore.isConsumed(anyString(), anyString(), anyString())).thenReturn(false);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-ack-trace", TestPayload.class))
                    .thenReturn(buildMessage("topic-ack-trace", "digest-ack-trace", new TestPayload("ORD-A", "ack-trace")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-ack-trace", "digest-ack-trace", "message-ack-trace",
                            "topic-ack-trace", 0, "group-ack-trace", 0L, "ORD-A", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-ack-trace", "digest-ack-trace", "message-ack-trace",
                            "topic-ack-trace", 0, "group-ack-trace", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenReturn(new ConsumerOffsetRecord("topic-ack-trace-0-group-ack-trace", "topic-ack-trace", 0,
                            "group-ack-trace", 1L, null, java.time.Instant.now(), java.time.Instant.now()));
            RecordingTraceContextBridge traceContextBridge = new RecordingTraceContextBridge();
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    mock(MessageTransportConsumerBinder.class),
                    consumerStateStore,
                    digestGenerator,
                    recordFactory,
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofMillis(100),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    traceContextBridge
            );
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            Map<String, String> attributes = Map.of(
                    "traceparent", "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01",
                    "tracestate", "vendor=ack"
            );

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-ack-trace", "topic-ack-trace", "group-ack-trace", message -> { }),
                    new TransportMessageBatch(
                            List.of(new TransportMessageRecord("topic-ack-trace", 0, 0L, null, "record-ack-trace", attributes)),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
                assertThat(traceContextBridge.openedScopes()).hasSizeGreaterThanOrEqualTo(2);
                assertThat(traceContextBridge.openedScopes())
                        .allSatisfy(scope -> assertThat(scope)
                                .containsEntry("traceparent", "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01")
                                .containsEntry("tracestate", "vendor=ack"));
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRestoreAndPersistOffsetsAroundRebalance() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        TransportTopicPartition topicPartition = new TransportTopicPartition("topic-r", 0);
        ConsumerOffsetRecord storedOffset = new ConsumerOffsetRecord("topic-r-0-group-r", "topic-r", 0, "group-r", 5L, null,
                java.time.Instant.now(), java.time.Instant.now());
        when(consumerStateStore.findOffset("topic-r", 0, "group-r")).thenReturn(Optional.of(storedOffset));
        when(recordFactory.buildConsumerOffsetRecord(eq("topic-r"), eq(0), eq("group-r"), eq(6L), isNull())).thenReturn(
                new ConsumerOffsetRecord("topic-r-0-group-r", "topic-r", 0, "group-r", 6L, null,
                        java.time.Instant.now(), java.time.Instant.now())
        );

        Class<?> rebalanceListenerClass = Arrays.stream(ConsumerRuntimeOrchestrator.class.getDeclaredClasses())
                .filter(candidate -> candidate.getSimpleName().equals("ReliableConsumerRebalanceListener"))
                .findFirst()
                .orElseThrow();
        Constructor<?> constructor = rebalanceListenerClass.getDeclaredConstructor(ConsumerStateStore.class,
                ReliableMessageRecordFactory.class);
        constructor.setAccessible(true);
        Object rebalanceListener = constructor.newInstance(consumerStateStore, recordFactory);
        Method onPartitionsAssigned = rebalanceListenerClass.getMethod("onPartitionsAssigned", TransportSeekableConsumer.class,
                java.util.Collection.class, String.class);
        Method onPartitionsRevokedAfterCommit = rebalanceListenerClass.getMethod("onPartitionsRevokedAfterCommit",
                TransportSeekableConsumer.class, java.util.Collection.class, String.class);

        TestSeekableConsumer consumer = new TestSeekableConsumer();
        consumer.position = new org.dw.reliablemessage.core.transport.TransportConsumerPosition(6L, null);

        onPartitionsAssigned.invoke(rebalanceListener, consumer, List.of(topicPartition), "group-r");
        onPartitionsRevokedAfterCommit.invoke(rebalanceListener, consumer, List.of(topicPartition), "group-r");

        assertThat(consumer.seekPartition).isEqualTo(topicPartition);
        assertThat(consumer.seekPosition.offset()).isEqualTo(5L);
        verify(consumerStateStore).saveOffset(argThat(offsetRecord -> offsetRecord.offset() == 6L));
    }

    @Test
    void shouldReportNotRunningWhenAnyTransportHandleStops() {
        MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
        MessageTransportConsumerHandle handle = mock(MessageTransportConsumerHandle.class);
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ExecutorService executor = newBusinessExecutor();
        try {
            when(consumerBinder.bind(any(), any(), any())).thenReturn(List.of(handle));
            when(handle.isRunning()).thenReturn(false);
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    consumerBinder,
                    consumerStateStore,
                    digestGenerator,
                    recordFactory,
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofMillis(100),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    ReliableMessageTraceContextBridge.NO_OP
            );

            orchestrator.start(new org.dw.reliablemessage.core.listener.ListenerRegistry(
                    List.of(buildListener("listener-running", "topic-running", "group-running", message -> { }))
            ));

            verify(handle).start();
            assertThat(orchestrator.isRunning()).isFalse();
        } finally {
            executor.shutdownNow();
        }
    }

    @SuppressWarnings("unchecked")
    private ConsumerRuntimeOrchestrator newOrchestrator(ConsumerStateStore consumerStateStore,
                                                        ExecutorService executor,
                                                        int batchCommitSize,
                                                        ReliableMessageDigestGenerator digestGenerator,
                                                        ReliableMessageRecordFactory recordFactory) {
        MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
        return new ConsumerRuntimeOrchestrator(
                consumerBinder,
                consumerStateStore,
                digestGenerator,
                recordFactory,
                executor,
                Duration.ofSeconds(5),
                Duration.ofMillis(100),
                batchCommitSize,
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );
    }

    private RegisteredListener buildListener(String id,
                                             String topic,
                                             String group,
                                             org.dw.reliablemessage.core.listener.ListenerInvoker invoker) {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler-" + id, TestPayload.class)
                .id(id)
                .topic(topic)
                .group(group)
                .timeout(Duration.ofSeconds(5))
                .build();
        return new RegisteredListener(definition, invoker);
    }

    private TransportMessageRecord buildRecord(String topic, long offset, String value) {
        return new TransportMessageRecord(topic, 0, offset, null, value, java.util.Map.of());
    }

    private ReliableMessage<TestPayload> buildMessage(String topic, String digest, TestPayload payload) {
        ReliableMessage<TestPayload> message = ReliableMessage.of(topic, "TYPE", "DEFAULT", payload.orderNo(), payload);
        message.setDigest(digest);
        message.setHeader(new ReliableMessageHeader("message-" + payload.orderNo(), "message-" + payload.orderNo(),
                "test", "127.0.0.1", java.time.Instant.now()));
        return message;
    }

    private ExecutorService newBusinessExecutor() {
        return Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "reliable-message-business-test"));
    }

    private void awaitAssertion(Runnable assertion) {
        long deadline = System.currentTimeMillis() + 5_000L;
        AssertionError lastAssertionError = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                assertion.run();
                return;
            } catch (AssertionError assertionError) {
                lastAssertionError = assertionError;
                sleepSilently(50L);
            }
        }
        if (lastAssertionError != null) {
            throw lastAssertionError;
        }
    }

    private void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class TestTransportAcknowledgment implements TransportAcknowledgment {

        private final java.util.List<Integer> indexes = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final AtomicReference<String> ackThreadName = new AtomicReference<>();
        private volatile boolean acknowledgedAll;
        private volatile Runnable onAcknowledge = () -> {
        };

        @Override
        public void acknowledge() {
            acknowledgedAll = true;
            onAcknowledge.run();
        }

        @Override
        public void acknowledge(int index) {
            indexes.add(index);
            onAcknowledge.run();
        }

        private java.util.List<Integer> indexes() {
            return indexes;
        }

        private boolean acknowledgedAll() {
            return acknowledgedAll;
        }

        private AtomicReference<String> ackThreadName() {
            return ackThreadName;
        }

        private void onAcknowledge(Runnable callback) {
            this.onAcknowledge = callback;
        }
    }

    private static final class TestSeekableConsumer implements TransportSeekableConsumer {

        private TransportTopicPartition seekPartition;
        private org.dw.reliablemessage.core.transport.TransportConsumerPosition seekPosition;
        private org.dw.reliablemessage.core.transport.TransportConsumerPosition position;

        @Override
        public void seek(TransportTopicPartition partition,
                         org.dw.reliablemessage.core.transport.TransportConsumerPosition position) {
            this.seekPartition = partition;
            this.seekPosition = position;
        }

        @Override
        public org.dw.reliablemessage.core.transport.TransportConsumerPosition position(TransportTopicPartition partition) {
            return position;
        }
    }

    public record TestPayload(String orderNo, String content) {
    }

    private static final class RecordingTraceContextBridge implements ReliableMessageTraceContextBridge {

        private final AtomicReference<Map<String, String>> lastOpened = new AtomicReference<>(Map.of());
        private final List<Map<String, String>> openedScopes = new CopyOnWriteArrayList<>();

        @Override
        public TraceScope openScope(Map<String, String> attributes) {
            Map<String, String> captured = attributes == null ? Map.of() : Map.copyOf(attributes);
            lastOpened.set(captured);
            openedScopes.add(captured);
            return ReliableMessageTraceContextBridge.NoopTraceScope.INSTANCE;
        }

        private Map<String, String> lastOpened() {
            return lastOpened.get();
        }

        private List<Map<String, String>> openedScopes() {
            return openedScopes;
        }
    }
}
