package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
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
import org.slf4j.MDC;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import quick.start.boot.core.context.TTLContext;

/**
 * 消费运行时编排器测试。
 */
class ConsumerRuntimeOrchestratorTest {

    @Test
    void shouldFailFastWhenNoRegisteredListeners() {
        ExecutorService executor = newBusinessExecutor();
        try {
            MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    consumerBinder,
                    mock(ConsumerStateStore.class),
                    mock(ReliableMessageDigestGenerator.class),
                    mock(ReliableMessageRecordFactory.class),
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofMillis(100),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    ReliableMessageTraceContextBridge.NO_OP
            );

            assertThatThrownBy(() -> orchestrator.start(new org.dw.reliablemessage.core.listener.ListenerRegistry(List.of())))
                    .isInstanceOf(org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException.class)
                    .hasMessageContaining("未检测到任何 reliable-message 监听器")
                    .hasMessageContaining("@ReliableMessageListener")
                    .hasMessageContaining("ListenerDefinition");
            verify(consumerBinder, never()).bind(any(), any(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldSkipBusinessInvocationWhenMessageAlreadyConsumed() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-duplicate", TestPayload.class))
                    .thenReturn(buildMessage("topic-a", "digest-duplicate", new TestPayload("ORD-1", "duplicate")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-duplicate", "digest-duplicate", "message-1", "topic-a", 0, "group-a", 0L,
                            "ORD-1", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-1", "digest-duplicate", "message-1", "topic-a", 0, "group-a", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ALREADY_CONSUMED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 2, digestGenerator, recordFactory);
            java.util.concurrent.atomic.AtomicBoolean invoked = new java.util.concurrent.atomic.AtomicBoolean(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "processRecord",
                    buildListener("listener-a", "topic-a", "group-a", message -> invoked.set(true)),
                    buildRecord("topic-a", 0L, "record-duplicate")
            );

            assertThat(invoked).isFalse();
            verify(consumerStateStore, never()).markConsumerMessageFailed(anyString());
            verify(consumerStateStore).saveConsumerWorkRecord(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldSkipBusinessInvocationWhenMessageAlreadyParked() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-parked", TestPayload.class))
                    .thenReturn(buildMessage("topic-parked", "digest-parked", new TestPayload("ORD-PK", "parked")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-parked", "digest-parked", "message-parked", "topic-parked", 0, "group-parked", 0L,
                            "ORD-PK", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-parked", "digest-parked", "message-parked", "topic-parked", 0, "group-parked", 0L,
                            "TYPE", "DEFAULT", "reliable-message.parked", "消息已进入停车场，忽略重复投递", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ALREADY_PARKED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            AtomicReference<Boolean> invoked = new AtomicReference<>(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-parked", "topic-parked", "group-parked", message -> invoked.set(true)),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-parked", 0L, "record-parked")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(invoked.get()).isFalse();
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
                verify(consumerStateStore, never()).markConsumerMessageFailed(anyString());
                verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
                verify(consumerStateStore).saveOffset(any());
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldCommitOffsetsByBatchBoundary() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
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
                ArgumentCaptor<ConsumerCommitRecord> commitCaptor = ArgumentCaptor.forClass(ConsumerCommitRecord.class);
                verify(consumerStateStore, org.mockito.Mockito.times(2)).saveConsumerCommitRecord(commitCaptor.capture());
                verify(consumerStateStore, org.mockito.Mockito.times(2)).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getAllValues())
                        .extracting(ConsumerOffsetRecord::offset)
                        .containsExactly(2L, 3L);
                assertThat(commitCaptor.getAllValues())
                        .extracting(ConsumerCommitRecord::offset)
                        .containsExactly(2L, 3L);
                assertThat(commitLedgerInvocationSequence(consumerStateStore))
                        .containsExactly(
                                "saveConsumerCommitRecord",
                                "markConsumerCommitAcked",
                                "saveOffset",
                                "markConsumerCommitOffsetSaved",
                                "saveConsumerCommitRecord",
                                "markConsumerCommitAcked",
                                "saveOffset",
                                "markConsumerCommitOffsetSaved"
                        );
                assertThat(acknowledgment.indexes()).containsExactly(1);
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldCommitAckablePrefixAndBlockAfterHandleFail() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-1" -> buildMessage("topic-block", "digest-ok-1", new TestPayload("ORD-1", "first"));
                case "record-fail" -> buildMessage("topic-block", "digest-fail", new TestPayload("ORD-2", "second"));
                case "record-ok-2" -> buildMessage("topic-block", "digest-ok-2", new TestPayload("ORD-3", "third"));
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-block", "topic-block", "group-block", message -> {
                        TestPayload payload = (TestPayload) message.getPayload();
                        if ("ORD-2".equals(payload.orderNo())) {
                            throw new IllegalStateException("boom");
                        }
                    }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-block", 0L, "record-ok-1"),
                                    buildRecord("topic-block", 1L, "record-fail"),
                                    buildRecord("topic-block", 2L, "record-ok-2")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerOffsetRecord> offsetCaptor = ArgumentCaptor.forClass(ConsumerOffsetRecord.class);
                verify(consumerStateStore).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getValue().offset()).isEqualTo(1L);
                assertThat(acknowledgment.indexes()).containsExactly(0);
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldScheduleRetryAckCurrentRecordAndBlockFollowingRecordsWhenRetryThenBlockFailsInitially() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-retry" -> buildMessage("topic-retry", "digest-retry", new TestPayload("ORD-RT", "retry"));
                case "record-after-retry" -> buildMessage("topic-retry", "digest-after-retry", new TestPayload("ORD-RA", "after"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            java.util.concurrent.atomic.AtomicInteger invokedCount = new java.util.concurrent.atomic.AtomicInteger();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener(
                            "listener-retry-block",
                            "topic-retry",
                            "group-retry",
                            ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                            new ConsumerRetryOptions(3, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30)),
                             message -> {
                                invokedCount.incrementAndGet();
                                 TestPayload payload = (TestPayload) message.getPayload();
                                 if ("ORD-RT".equals(payload.orderNo())) {
                                     throw new IllegalStateException("retry-me");
                                }
                            }
                    ),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-retry", 0L, "record-retry"),
                                    buildRecord("topic-retry", 1L, "record-after-retry")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerRetryHandoffCommand> handoffCaptor = ArgumentCaptor.forClass(ConsumerRetryHandoffCommand.class);
                verify(consumerStateStore).handoffConsumerMessageToRetry(handoffCaptor.capture());
                ConsumerRetryRecord retryRecord = handoffCaptor.getValue().retryRecord();
                assertThat(retryRecord.claimId()).isEqualTo("msg-0");
                assertThat(retryRecord.listenerId()).isEqualTo("listener-retry-block");
                assertThat(retryRecord.topic()).isEqualTo("topic-retry");
                assertThat(retryRecord.groupId()).isEqualTo("group-retry");
                assertThat(retryRecord.offset()).isZero();
                assertThat(retryRecord.digest()).isEqualTo("digest-retry");
                assertThat(retryRecord.payload()).isEqualTo("record-retry");
                assertThat(retryRecord.attempt()).isEqualTo(2);
                assertThat(retryRecord.maxAttempts()).isEqualTo(3);
                assertThat(retryRecord.lastFailureCode()).isEqualTo("reliable-message.handle");
                assertThat(retryRecord.lastFailureReason()).contains("retry-me");
                assertThat(retryRecord.state()).isEqualTo(ConsumerRetryState.WAITING);
                ConsumerBlockRecord blockRecord = handoffCaptor.getValue().blockRecord();
                assertThat(blockRecord.id()).isEqualTo("msg-0-block");
                assertThat(blockRecord.claimId()).isEqualTo("msg-0");
                assertThat(blockRecord.retryId()).isEqualTo(retryRecord.id());
                assertThat(blockRecord.listenerId()).isEqualTo("listener-retry-block");
                assertThat(blockRecord.topic()).isEqualTo("topic-retry");
                assertThat(blockRecord.groupId()).isEqualTo("group-retry");
                assertThat(blockRecord.offset()).isZero();
                assertThat(blockRecord.state()).isEqualTo(ConsumerBlockState.ACTIVE);
                assertThat(acknowledgment.indexes()).containsExactly(0);
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                assertThat(invokedCount.get()).isEqualTo(1);
                verify(consumerStateStore, never()).saveConsumerRetryRecord(any());
                verify(consumerStateStore, never()).saveConsumerBlockRecord(any());
                verify(consumerStateStore, never()).markConsumerMessageRetryWaiting(anyString(), anyString(), any());
                verify(consumerStateStore, never()).markConsumerMessageFailed(anyString(), anyString());
                verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
                verify(consumerStateStore).saveOffset(argThat(offset -> offset.offset() == 1L));
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepBlockPolicyWithoutCreatingRetryTask() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-block-no-retry", TestPayload.class))
                    .thenReturn(buildMessage("topic-block-no-retry", "digest-block-no-retry", new TestPayload("ORD-BNR", "bad")));
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-block-no-retry", "topic-block-no-retry", "group-block-no-retry", message -> {
                        throw new IllegalStateException("block-me");
                    }),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-block-no-retry", 0L, "record-block-no-retry")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore, never()).saveConsumerRetryRecord(any());
                verify(consumerStateStore).markConsumerMessageFailed(anyString(), anyString());
                verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepParkPolicyWithoutCreatingRetryTask() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-park-no-retry", TestPayload.class))
                    .thenReturn(buildMessage("topic-park-no-retry", "digest-park-no-retry", new TestPayload("ORD-PNR", "bad")));
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-park-no-retry", "topic-park-no-retry", "group-park-no-retry",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE,
                            message -> {
                                throw new IllegalStateException("park-me");
                            }),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-park-no-retry", 0L, "record-park-no-retry")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore, never()).saveConsumerRetryRecord(any());
                verify(consumerStateStore).saveConsumerParkedRecord(any());
                verify(consumerStateStore).parkConsumerMessageRecord(anyString(), anyString(), any());
                verify(consumerStateStore, never()).markConsumerMessageFailed(anyString(), anyString());
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotCommitWhenRetryHandoffCannotBeCompletedAtomically() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-retry-owner-lost", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-owner-lost", "digest-retry-owner-lost", new TestPayload("ORD-ROL", "bad")));
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            when(consumerStateStore.handoffConsumerMessageToRetry(any())).thenReturn(false);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-retry-owner-lost", "topic-retry-owner-lost", "group-retry-owner-lost",
                            ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                            message -> {
                                throw new IllegalStateException("owner-lost");
                            }),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-retry-owner-lost", 0L, "record-retry-owner-lost")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore).handoffConsumerMessageToRetry(any());
                verify(consumerStateStore, never()).saveConsumerRetryRecord(any());
                verify(consumerStateStore, never()).deleteConsumerRetryRecord(anyString());
                verify(consumerStateStore, never()).saveConsumerBlockRecord(any());
                verify(consumerStateStore, never()).deleteConsumerBlockRecord(anyString());
                verify(consumerStateStore, never()).markConsumerMessageRetryWaiting(anyString(), anyString(), any());
                verify(consumerStateStore, never()).saveOffset(any());
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldSkipDispatchWhenDurableBlockExistsForPartition() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            stubDefaultRecordFactories(recordFactory);
        when(consumerStateStore.findBlockingConsumerBlockRecord("listener-durable-block", "group-durable-block", "topic-durable-block", 0))
                    .thenReturn(Optional.of(new ConsumerBlockRecord(
                            "block-existing",
                            "claim-existing",
                            "retry-existing",
                            "listener-durable-block",
                            "topic-durable-block",
                            0,
                            "group-durable-block",
                            0L,
                            "ORD-BLOCK",
                            "digest-block",
                            "message-block",
                            "reliable-message.handle",
                            "retry waiting",
                            ConsumerBlockState.ACTIVE,
                            java.time.Instant.now(),
                            java.time.Instant.now()
                    )));
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            java.util.concurrent.atomic.AtomicBoolean invoked = new java.util.concurrent.atomic.AtomicBoolean(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-durable-block", "topic-durable-block", "group-durable-block", message -> invoked.set(true)),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-durable-block", 1L, "record-durable-block")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(invoked.get()).isFalse();
                verify(digestGenerator, never()).deserialize(anyString(), any());
                verify(consumerStateStore, never()).tryClaimConsumerMessageRecord(any(), any());
                verify(consumerStateStore, never()).saveOffset(any());
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteRetryAndDeleteBlockWhenConsumerRetrySucceeds() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-success",
                    "topic-retry-success",
                    "group-retry-success",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    message -> { }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-success",
                    "msg-success",
                    listener.definition().getId(),
                    "topic-retry-success",
                    "group-retry-success",
                    "record-retry-success",
                    2,
                    3
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-success"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-success")).thenReturn(true);
            when(digestGenerator.deserialize("record-retry-success", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-success", "digest-retry-success", new TestPayload("ORD-RS", "ok")));
            when(consumerStateStore.markConsumerMessageConsumedAfterRetry(eq("msg-success"), any())).thenReturn(true);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-success"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(consumerStateStore).markConsumerMessageConsumedAfterRetry(eq("msg-success"), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-success"), anyString(), any());
            verify(consumerStateStore).deleteConsumerBlockRecord("msg-success-block");
            verify(consumerStateStore, never()).saveOffset(any());
            verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReleaseRetryWithoutTerminalWritesWhenRetryLeaseLost() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            CountDownLatch renewAttempted = new CountDownLatch(1);
            RegisteredListener listener = buildListener(
                    "listener-retry-lease-lost",
                    "topic-retry-lease-lost",
                    "group-retry-lease-lost",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    new ConsumerRetryOptions(3, Duration.ofMillis(300), 2.0d, Duration.ofSeconds(1)),
                    message -> {
                        awaitLatch(renewAttempted);
                    }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-lease-lost",
                    "msg-lease-lost",
                    listener.definition().getId(),
                    "topic-retry-lease-lost",
                    "group-retry-lease-lost",
                    "record-retry-lease-lost",
                    2,
                    3
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-lease-lost"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-lease-lost")).thenReturn(true);
            when(consumerStateStore.renewConsumerRetry(eq("retry-lease-lost"), anyString(), any())).thenAnswer(invocation -> {
                renewAttempted.countDown();
                return false;
            });
            when(digestGenerator.deserialize("record-retry-lease-lost", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-lease-lost", "digest-retry-lease-lost", new TestPayload("ORD-RLL", "ok")));

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(consumerStateStore).renewConsumerRetry(eq("retry-lease-lost"), anyString(), any());
            verify(consumerStateStore, never()).markConsumerMessageConsumedAfterRetry(anyString(), any());
            verify(consumerStateStore, never()).markConsumerRetryCompleted(anyString(), anyString(), any());
            verify(consumerStateStore, never()).deleteConsumerBlockRecord(anyString());
            verify(consumerStateStore).releaseConsumerRetry(eq("retry-lease-lost"), anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteRetryTaskWithoutInvokingListenerWhenClaimAlreadyResolved() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            AtomicReference<Boolean> invoked = new AtomicReference<>(false);
            RegisteredListener listener = buildListener(
                    "listener-retry-resolved",
                    "topic-retry-resolved",
                    "group-retry-resolved",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    message -> invoked.set(true)
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-resolved",
                    "msg-resolved",
                    listener.definition().getId(),
                    "topic-retry-resolved",
                    "group-retry-resolved",
                    "record-retry-resolved",
                    2,
                    3
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-resolved"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-resolved")).thenReturn(false);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-resolved"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            assertThat(invoked.get()).isFalse();
            verify(digestGenerator, never()).deserialize(anyString(), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-resolved"), anyString(), any());
            verify(consumerStateStore).deleteConsumerBlockRecord("msg-resolved-block");
            verify(consumerStateStore, never()).markConsumerMessageConsumedAfterRetry(anyString(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepDurableBlockWhenResolvedClaimWasRetryExhausted() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-exhausted-resolved",
                    "topic-retry-exhausted-resolved",
                    "group-retry-exhausted-resolved",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    message -> { }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-exhausted-resolved",
                    "msg-exhausted-resolved",
                    listener.definition().getId(),
                    "topic-retry-exhausted-resolved",
                    "group-retry-exhausted-resolved",
                    "record-retry-exhausted-resolved",
                    2,
                    2
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-exhausted-resolved"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-exhausted-resolved")).thenReturn(false);
            when(consumerStateStore.isConsumerMessageRetryExhausted("msg-exhausted-resolved")).thenReturn(true);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-exhausted-resolved"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(digestGenerator, never()).deserialize(anyString(), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-exhausted-resolved"), anyString(), any());
            verify(consumerStateStore).markConsumerBlockRetryExhausted(eq("msg-exhausted-resolved-block"), any());
            verify(consumerStateStore, never()).deleteConsumerBlockRecord(anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldMarkRetryOrphanedWhenListenerWasRemoved() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-orphaned",
                    "msg-orphaned",
                    "listener-removed",
                    "topic-orphaned",
                    "group-orphaned",
                    "record-orphaned",
                    2,
                    3
            );

            ReflectionTestUtils.invokeMethod(orchestrator, "processConsumerRetry", retryRecord);

            verify(consumerStateStore).markConsumerRetryOrphaned(eq("retry-orphaned"), eq("listener-not-found"), any());
            verify(consumerStateStore, never()).tryAcquireConsumerRetry(anyString(), anyString(), any(), any());
            verify(digestGenerator, never()).deserialize(anyString(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldNotRequireConsumerHandleWhenRetrySucceeds() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-recovery-fail",
                    "topic-retry-recovery-fail",
                    "group-retry-recovery-fail",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    message -> { }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-recovery-fail",
                    "msg-recovery-fail",
                    listener.definition().getId(),
                    "topic-retry-recovery-fail",
                    "group-retry-recovery-fail",
                    "record-retry-recovery-fail",
                    2,
                    3
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-recovery-fail"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-recovery-fail")).thenReturn(true);
            when(digestGenerator.deserialize("record-retry-recovery-fail", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-recovery-fail", "digest-retry-recovery-fail", new TestPayload("ORD-RF", "ok")));
            when(consumerStateStore.markConsumerMessageConsumedAfterRetry(eq("msg-recovery-fail"), any())).thenReturn(true);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-recovery-fail"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(consumerStateStore).markConsumerMessageConsumedAfterRetry(eq("msg-recovery-fail"), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-recovery-fail"), anyString(), any());
            verify(consumerStateStore).deleteConsumerBlockRecord("msg-recovery-fail-block");
            verify(consumerStateStore, never()).releaseConsumerRetry(eq("retry-recovery-fail"), anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRescheduleRetryWhenAttemptStillAvailable() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-reschedule",
                    "topic-retry-reschedule",
                    "group-retry-reschedule",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    new ConsumerRetryOptions(4, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30)),
                    message -> {
                        throw new IllegalStateException("again");
                    }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-reschedule",
                    "msg-reschedule",
                    listener.definition().getId(),
                    "topic-retry-reschedule",
                    "group-retry-reschedule",
                    "record-retry-reschedule",
                    2,
                    4
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-reschedule"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-reschedule")).thenReturn(true);
            when(digestGenerator.deserialize("record-retry-reschedule", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-reschedule", "digest-retry-reschedule", new TestPayload("ORD-RR", "bad")));
            when(consumerStateStore.rescheduleConsumerRetryRecord(any(), anyString())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            ArgumentCaptor<ConsumerRetryRecord> retryCaptor = ArgumentCaptor.forClass(ConsumerRetryRecord.class);
            verify(consumerStateStore).rescheduleConsumerRetryRecord(retryCaptor.capture(), anyString());
            assertThat(retryCaptor.getValue().attempt()).isEqualTo(3);
            assertThat(retryCaptor.getValue().state()).isEqualTo(ConsumerRetryState.WAITING);
            assertThat(retryCaptor.getValue().lastFailureReason()).contains("again");
            verify(consumerStateStore, never()).markConsumerMessageFailedAfterRetry(anyString(), any());
            verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockClaimWhenRetryThenBlockExhausted() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-exhausted",
                    "topic-retry-exhausted",
                    "group-retry-exhausted",
                    ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                    new ConsumerRetryOptions(2, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30)),
                    message -> {
                        throw new IllegalStateException("still-bad");
                    }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-exhausted",
                    "msg-exhausted",
                    listener.definition().getId(),
                    "topic-retry-exhausted",
                    "group-retry-exhausted",
                    "record-retry-exhausted",
                    2,
                    2
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-exhausted"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-exhausted")).thenReturn(true);
            when(digestGenerator.deserialize("record-retry-exhausted", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-exhausted", "digest-retry-exhausted", new TestPayload("ORD-RB", "bad")));
            when(consumerStateStore.markConsumerMessageFailedAfterRetry(eq("msg-exhausted"), any())).thenReturn(true);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-exhausted"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(consumerStateStore).markConsumerMessageFailedAfterRetry(eq("msg-exhausted"), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-exhausted"), anyString(), any());
            verify(consumerStateStore).markConsumerBlockRetryExhausted(eq("msg-exhausted-block"), any());
            verify(consumerStateStore, never()).deleteConsumerBlockRecord(anyString());
            verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
            verify(consumerStateStore, never()).saveOffset(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldParkClaimWhenRetryThenParkExhausted() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            stubDefaultRecordFactories(recordFactory);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            RegisteredListener listener = buildListener(
                    "listener-retry-park",
                    "topic-retry-park",
                    "group-retry-park",
                    ConsumerFailurePolicy.RETRY_THEN_PARK,
                    new ConsumerRetryOptions(2, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30)),
                    message -> {
                        throw new IllegalStateException("park-me");
                    }
            );
            Map<String, RegisteredListener> listenersById = (Map<String, RegisteredListener>) ReflectionTestUtils.getField(
                    orchestrator,
                    "listenersById"
            );
            listenersById.put(listener.definition().getId(), listener);
            TestMessageTransportConsumerHandle handle = new TestMessageTransportConsumerHandle();
            Map<String, MessageTransportConsumerHandle> handlesByListenerId = (Map<String, MessageTransportConsumerHandle>) ReflectionTestUtils.getField(
                    orchestrator,
                    "handlesByListenerId"
            );
            handlesByListenerId.put(listener.definition().getId(), handle);
            ConsumerRetryRecord retryRecord = buildRetryRecord(
                    "retry-park",
                    "msg-park",
                    listener.definition().getId(),
                    "topic-retry-park",
                    "group-retry-park",
                    "record-retry-park",
                    2,
                    2
            );
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of(retryRecord));
            when(consumerStateStore.tryAcquireConsumerRetry(eq("retry-park"), anyString(), any(), any()))
                    .thenReturn(true);
            when(consumerStateStore.isConsumerMessageRetryWaiting("msg-park")).thenReturn(true);
            when(digestGenerator.deserialize("record-retry-park", TestPayload.class))
                    .thenReturn(buildMessage("topic-retry-park", "digest-retry-park", new TestPayload("ORD-RP", "bad")));
            when(consumerStateStore.parkConsumerMessageRecordAfterRetry(eq("msg-park"), any(), any())).thenReturn(true);
            when(consumerStateStore.markConsumerRetryCompleted(eq("retry-park"), anyString(), any())).thenReturn(true);

            ReflectionTestUtils.invokeMethod(orchestrator, "processDueConsumerRetries");

            verify(consumerStateStore).saveConsumerParkedRecord(any());
            verify(consumerStateStore).parkConsumerMessageRecordAfterRetry(eq("msg-park"), any(), any());
            verify(consumerStateStore).markConsumerRetryCompleted(eq("retry-park"), anyString(), any());
            verify(consumerStateStore).deleteConsumerBlockRecord("msg-park-block");
            verify(consumerStateStore, never()).saveOffset(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotCommitPastDecodeFail() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> {
                String raw = invocation.getArgument(0, String.class);
                if ("record-ok".equals(raw)) {
                    return buildMessage("topic-decode-block", "digest-ok", new TestPayload("ORD-1", "first"));
                }
                if ("record-decode-fail".equals(raw)) {
                    throw new IllegalArgumentException("bad-json");
                }
                throw new IllegalArgumentException("unknown record");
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
            when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("raw-work", "", "", "topic-decode-block", 0, "group-decode-block", 1L,
                            "", "", "reliable-message.decode", "反序列化消费消息失败", "record-decode-fail",
                            java.time.Instant.now(), 1, java.time.Instant.now()));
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-decode-block", "topic-decode-block", "group-decode-block", message -> { }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-decode-block", 0L, "record-ok"),
                                    buildRecord("topic-decode-block", 1L, "record-decode-fail")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerOffsetRecord> offsetCaptor = ArgumentCaptor.forClass(ConsumerOffsetRecord.class);
                verify(consumerStateStore).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getValue().offset()).isEqualTo(1L);
                assertThat(acknowledgment.indexes()).containsExactly(0);
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldBlockAckWhenClaimStillInProgress() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-in-progress", TestPayload.class))
                    .thenReturn(buildMessage("topic-in-progress", "digest-in-progress", new TestPayload("ORD-P", "in-progress")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-in-progress", "digest-in-progress", "message-in-progress",
                            "topic-in-progress", 0, "group-in-progress", 0L, "ORD-P", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-in-progress", "digest-in-progress", "message-in-progress",
                            "topic-in-progress", 0, "group-in-progress", 0L,
                            "TYPE", "DEFAULT", "reliable-message.in_progress", "消息仍在处理中，本次投递暂不放行提交",
                            "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.IN_PROGRESS);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            AtomicReference<Boolean> invoked = new AtomicReference<>(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-in-progress", "topic-in-progress", "group-in-progress", message -> invoked.set(true)),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-in-progress", 0L, "record-in-progress")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(invoked.get()).isFalse();
                assertThat(acknowledgment.indexes()).isEmpty();
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                verify(consumerStateStore, never()).saveOffset(any());
                verify(consumerStateStore).saveConsumerWorkRecord(any());
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepAckBlockedWhenClaimStillInProgressUnderParkAndAdvancePolicy() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-in-progress", TestPayload.class))
                    .thenReturn(buildMessage("topic-in-progress", "digest-in-progress", new TestPayload("ORD-P", "in-progress")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-in-progress", "digest-in-progress", "message-in-progress",
                            "topic-in-progress", 0, "group-in-progress", 0L, "ORD-P", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-in-progress", "digest-in-progress", "message-in-progress",
                            "topic-in-progress", 0, "group-in-progress", 0L,
                            "TYPE", "DEFAULT", "reliable-message.in_progress", "消息仍在处理中，本次投递暂不放行提交",
                            "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.IN_PROGRESS);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-in-progress-park", "topic-in-progress", "group-in-progress",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE, message -> { }),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-in-progress", 0L, "record-in-progress")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(acknowledgment.indexes()).isEmpty();
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                verify(consumerStateStore, never()).saveOffset(any());
                verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotCommitAcrossBatchesUntilEarlierFailureRecovered() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-0" -> buildMessage("topic-cross-batch", "digest-ok-0", new TestPayload("ORD-1", "first"));
                case "record-fail-1" -> buildMessage("topic-cross-batch", "digest-fail-1", new TestPayload("ORD-2", "second"));
                case "record-ok-2" -> buildMessage("topic-cross-batch", "digest-ok-2", new TestPayload("ORD-3", "third"));
                case "record-retry-1" -> buildMessage("topic-cross-batch", "digest-fail-1", new TestPayload("ORD-2", "second-retry"));
                case "record-retry-2" -> buildMessage("topic-cross-batch", "digest-ok-2", new TestPayload("ORD-3", "third-retry"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            java.util.concurrent.atomic.AtomicBoolean failSecondOnce = new java.util.concurrent.atomic.AtomicBoolean(true);
            java.util.concurrent.atomic.AtomicInteger thirdRecordInvocationCount = new java.util.concurrent.atomic.AtomicInteger();
            RegisteredListener listener = buildListener("listener-cross-batch", "topic-cross-batch", "group-cross-batch", message -> {
                TestPayload payload = (TestPayload) message.getPayload();
                if ("ORD-2".equals(payload.orderNo()) && failSecondOnce.getAndSet(false)) {
                    throw new IllegalStateException("boom");
                }
                if ("ORD-3".equals(payload.orderNo())) {
                    thirdRecordInvocationCount.incrementAndGet();
                }
            });

            TestTransportAcknowledgment firstBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-cross-batch", 0L, "record-ok-0"),
                                    buildRecord("topic-cross-batch", 1L, "record-fail-1")
                            ),
                            firstBatchAck
                    )
            );

            TestTransportAcknowledgment secondBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-cross-batch", 2L, "record-ok-2")),
                            secondBatchAck
                    )
            );

            TestTransportAcknowledgment thirdBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-cross-batch", 1L, "record-retry-1")),
                            thirdBatchAck
                    )
            );

            TestTransportAcknowledgment fourthBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-cross-batch", 2L, "record-retry-2")),
                            fourthBatchAck
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerOffsetRecord> offsetCaptor = ArgumentCaptor.forClass(ConsumerOffsetRecord.class);
                verify(consumerStateStore, org.mockito.Mockito.times(3)).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getAllValues())
                        .extracting(ConsumerOffsetRecord::offset)
                        .containsExactly(1L, 2L, 3L);
                assertThat(firstBatchAck.indexes()).containsExactly(0);
                assertThat(secondBatchAck.indexes()).isEmpty();
                assertThat(secondBatchAck.acknowledgedAll()).isFalse();
                assertThat(thirdBatchAck.acknowledgedAll()).isTrue();
                assertThat(fourthBatchAck.acknowledgedAll()).isTrue();
                assertThat(thirdRecordInvocationCount.get()).isEqualTo(1);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepLaterFailureBlockedAfterEarlierFailureRecovered() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-fail-0" -> buildMessage("topic-multi-block", "digest-fail-0", new TestPayload("ORD-1", "first"));
                case "record-fail-1" -> buildMessage("topic-multi-block", "digest-fail-1", new TestPayload("ORD-2", "second"));
                case "record-retry-0" -> buildMessage("topic-multi-block", "digest-fail-0", new TestPayload("ORD-1", "first-retry"));
                case "record-ok-2" -> buildMessage("topic-multi-block", "digest-ok-2", new TestPayload("ORD-3", "third"));
                case "record-retry-1" -> buildMessage("topic-multi-block", "digest-fail-1", new TestPayload("ORD-2", "second-retry"));
                case "record-retry-2" -> buildMessage("topic-multi-block", "digest-ok-2", new TestPayload("ORD-3", "third-retry"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            java.util.Set<String> failOnceOrders = java.util.concurrent.ConcurrentHashMap.newKeySet();
            failOnceOrders.add("ORD-1");
            failOnceOrders.add("ORD-2");
            java.util.concurrent.atomic.AtomicInteger thirdRecordInvocationCount = new java.util.concurrent.atomic.AtomicInteger();
            RegisteredListener listener = buildListener("listener-multi-block", "topic-multi-block", "group-multi-block", message -> {
                TestPayload payload = (TestPayload) message.getPayload();
                if (failOnceOrders.remove(payload.orderNo())) {
                    throw new IllegalStateException("boom-" + payload.orderNo());
                }
                if ("ORD-3".equals(payload.orderNo())) {
                    thirdRecordInvocationCount.incrementAndGet();
                }
            });

            TestTransportAcknowledgment firstBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-multi-block", 0L, "record-fail-0"),
                                    buildRecord("topic-multi-block", 1L, "record-fail-1")
                            ),
                            firstBatchAck
                    )
            );

            TestTransportAcknowledgment secondBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 0L, "record-retry-0")),
                            secondBatchAck
                    )
            );

            TestTransportAcknowledgment thirdBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 2L, "record-ok-2")),
                            thirdBatchAck
                    )
            );

            TestTransportAcknowledgment fourthBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 1L, "record-retry-1")),
                            fourthBatchAck
                    )
            );

            TestTransportAcknowledgment fifthBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 2L, "record-retry-2")),
                            fifthBatchAck
                    )
            );

            TestTransportAcknowledgment sixthBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 1L, "record-retry-1")),
                            sixthBatchAck
                    )
            );

            TestTransportAcknowledgment seventhBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-multi-block", 2L, "record-retry-2")),
                            seventhBatchAck
                    )
            );

            awaitAssertion(() -> {
                ArgumentCaptor<ConsumerOffsetRecord> offsetCaptor = ArgumentCaptor.forClass(ConsumerOffsetRecord.class);
                verify(consumerStateStore, org.mockito.Mockito.times(3)).saveOffset(offsetCaptor.capture());
                assertThat(offsetCaptor.getAllValues())
                        .extracting(ConsumerOffsetRecord::offset)
                        .containsExactly(1L, 2L, 3L);
                assertThat(firstBatchAck.indexes()).isEmpty();
                assertThat(firstBatchAck.acknowledgedAll()).isFalse();
                assertThat(secondBatchAck.acknowledgedAll()).isTrue();
                assertThat(thirdBatchAck.indexes()).isEmpty();
                assertThat(thirdBatchAck.acknowledgedAll()).isFalse();
                assertThat(fourthBatchAck.indexes()).isEmpty();
                assertThat(fourthBatchAck.acknowledgedAll()).isFalse();
                assertThat(fifthBatchAck.indexes()).isEmpty();
                assertThat(fifthBatchAck.acknowledgedAll()).isFalse();
                assertThat(sixthBatchAck.acknowledgedAll()).isTrue();
                assertThat(seventhBatchAck.acknowledgedAll()).isTrue();
                assertThat(thirdRecordInvocationCount.get()).isEqualTo(1);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldParkHandleFailureAndAllowBatchAckWhenPolicyAllows() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-1" -> buildMessage("topic-park-handle", "digest-ok-1", new TestPayload("ORD-1", "first"));
                case "record-fail" -> buildMessage("topic-park-handle", "digest-fail", new TestPayload("ORD-2", "second"));
                case "record-ok-2" -> buildMessage("topic-park-handle", "digest-ok-2", new TestPayload("ORD-3", "third"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-park-handle", "topic-park-handle", "group-park-handle",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE,
                            message -> {
                                if ("ORD-2".equals(((TestPayload) message.getPayload()).orderNo())) {
                                    throw new IllegalStateException("boom");
                                }
                            }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-park-handle", 0L, "record-ok-1"),
                                    buildRecord("topic-park-handle", 1L, "record-fail"),
                                    buildRecord("topic-park-handle", 2L, "record-ok-2")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore).saveConsumerParkedRecord(argThat(record ->
                        "digest-fail".equals(record.digest())
                                && "listener-park-handle".equals(record.listenerId())
                                && "reliable-message.handle".equals(record.code())));
                verify(consumerStateStore).parkConsumerMessageRecord(anyString(), anyString(), argThat(record ->
                        "digest-fail".equals(record.digest())
                                && org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED.name().equals(record.state())
                                && record.claimOwner() != null
                                && !record.claimOwner().isBlank()));
                verify(consumerStateStore, never()).markConsumerMessageFailed(anyString());
                verify(consumerStateStore).saveOffset(argThat(offsetRecord -> offsetRecord.offset() == 3L));
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldParkDecodeFailureAndAllowBatchAckWhenPolicyAllows() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-1" -> buildMessage("topic-park-decode", "digest-ok-1", new TestPayload("ORD-1", "first"));
                case "record-decode-fail" -> throw new IllegalArgumentException("bad-json");
                case "record-ok-2" -> buildMessage("topic-park-decode", "digest-ok-2", new TestPayload("ORD-3", "third"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            when(digestGenerator.deserialize("record-decode-fail"))
                    .thenAnswer(invocation -> buildMessage("topic-park-decode", "digest-decode-fail", new TestPayload("ORD-2", "second")));
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-park-decode", "topic-park-decode", "group-park-decode",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE, message -> { }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-park-decode", 0L, "record-ok-1"),
                                    buildRecord("topic-park-decode", 1L, "record-decode-fail"),
                                    buildRecord("topic-park-decode", 2L, "record-ok-2")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore).saveConsumerParkedRecord(argThat(record ->
                        "digest-decode-fail".equals(record.digest())
                                && "listener-park-decode".equals(record.listenerId())
                                && "reliable-message.decode".equals(record.code())));
                verify(consumerStateStore).parkConsumerMessageRecord(argThat(record ->
                        "digest-decode-fail".equals(record.digest())
                                && org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED.name().equals(record.state())));
                verify(consumerStateStore).saveOffset(argThat(offsetRecord -> offsetRecord.offset() == 3L));
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotCommitWhenParkingPersistenceFails() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-1" -> buildMessage("topic-park-fail", "digest-ok-1", new TestPayload("ORD-1", "first"));
                case "record-fail" -> buildMessage("topic-park-fail", "digest-fail", new TestPayload("ORD-2", "second"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            org.mockito.Mockito.doThrow(new IllegalStateException("park-store-down"))
                    .when(consumerStateStore).saveConsumerParkedRecord(any());
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-park-fail", "topic-park-fail", "group-park-fail",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE,
                            message -> {
                                if ("ORD-2".equals(((TestPayload) message.getPayload()).orderNo())) {
                                    throw new IllegalStateException("boom");
                                }
                            }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-park-fail", 0L, "record-ok-1"),
                                    buildRecord("topic-park-fail", 1L, "record-fail")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore).saveConsumerParkedRecord(any());
                verify(consumerStateStore, never()).parkConsumerMessageRecord(any());
                verify(consumerStateStore).saveOffset(argThat(offsetRecord -> offsetRecord.offset() == 1L));
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                assertThat(acknowledgment.indexes()).containsExactly(0);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRollbackParkedRecordWhenClaimParkingFails() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-1" -> buildMessage("topic-park-rollback", "digest-ok-1", new TestPayload("ORD-1", "first"));
                case "record-fail" -> buildMessage("topic-park-rollback", "digest-fail", new TestPayload("ORD-2", "second"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            org.mockito.Mockito.doThrow(new IllegalStateException("claim-park-down"))
                    .when(consumerStateStore).parkConsumerMessageRecord(anyString(), anyString(), any());
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-park-rollback", "topic-park-rollback", "group-park-rollback",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE,
                            message -> {
                                if ("ORD-2".equals(((TestPayload) message.getPayload()).orderNo())) {
                                    throw new IllegalStateException("boom");
                                }
                            }),
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-park-rollback", 0L, "record-ok-1"),
                                    buildRecord("topic-park-rollback", 1L, "record-fail")
                            ),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore).saveConsumerParkedRecord(argThat(record -> "digest-fail-parked".equals(record.id())));
                verify(consumerStateStore).parkConsumerMessageRecord(anyString(), anyString(), any());
                verify(consumerStateStore).deleteConsumerParkedRecord("digest-fail-parked");
                verify(consumerStateStore).saveOffset(argThat(offsetRecord -> offsetRecord.offset() == 1L));
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                assertThat(acknowledgment.indexes()).containsExactly(0);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotBlockFollowingBatchAfterEarlierRecordWasParked() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize(anyString(), eq(TestPayload.class))).thenAnswer(invocation -> switch (invocation.getArgument(0, String.class)) {
                case "record-ok-0" -> buildMessage("topic-park-cross-batch", "digest-ok-0", new TestPayload("ORD-1", "first"));
                case "record-fail-1" -> buildMessage("topic-park-cross-batch", "digest-fail-1", new TestPayload("ORD-2", "second"));
                case "record-ok-2" -> buildMessage("topic-park-cross-batch", "digest-ok-2", new TestPayload("ORD-3", "third"));
                default -> throw new IllegalArgumentException("unknown record");
            });
            stubDefaultRecordFactories(recordFactory);
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 50, digestGenerator, recordFactory);
            java.util.concurrent.atomic.AtomicInteger thirdRecordInvocationCount = new java.util.concurrent.atomic.AtomicInteger();
            RegisteredListener listener = buildListener("listener-park-cross-batch", "topic-park-cross-batch", "group-park-cross-batch",
                    ConsumerFailurePolicy.PARK_AND_ADVANCE, message -> {
                        TestPayload payload = (TestPayload) message.getPayload();
                        if ("ORD-2".equals(payload.orderNo())) {
                            throw new IllegalStateException("boom");
                        }
                        if ("ORD-3".equals(payload.orderNo())) {
                            thirdRecordInvocationCount.incrementAndGet();
                        }
                    });

            TestTransportAcknowledgment firstBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(
                                    buildRecord("topic-park-cross-batch", 0L, "record-ok-0"),
                                    buildRecord("topic-park-cross-batch", 1L, "record-fail-1")
                            ),
                            firstBatchAck
                    )
            );

            TestTransportAcknowledgment secondBatchAck = new TestTransportAcknowledgment();
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    listener,
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-park-cross-batch", 2L, "record-ok-2")),
                            secondBatchAck
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore, org.mockito.Mockito.times(2)).saveOffset(any());
                assertThat(firstBatchAck.acknowledgedAll()).isTrue();
                assertThat(secondBatchAck.acknowledgedAll()).isTrue();
                verify(consumerStateStore).parkConsumerMessageRecord(anyString(), anyString(), any());
                assertThat(thirdRecordInvocationCount.get()).isEqualTo(1);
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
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
                verify(consumerStateStore).tryClaimConsumerMessageRecord(any(), any());
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldPropagateTtlAndMdcToBusinessHandler() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-context", TestPayload.class))
                    .thenReturn(buildMessage("topic-context", "digest-context", new TestPayload("ORD-CTX", "context")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-context", "digest-context", "message-context",
                            "topic-context", 0, "group-context", 0L, "ORD-CTX", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-context", "digest-context", "message-context", "topic-context", 0, "group-context", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenReturn(new ConsumerOffsetRecord("topic-context-0-group-context", "topic-context", 0, "group-context", 1L, null,
                            java.time.Instant.now(), java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            AtomicReference<String> ttlTraceId = new AtomicReference<>();
            AtomicReference<String> mdcTraceId = new AtomicReference<>();

            TTLContext.put("rm-trace-id", "ttl-consume-1");
            MDC.put("rm-trace-id", "mdc-consume-1");
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-context", "topic-context", "group-context", message -> {
                        ttlTraceId.set(TTLContext.get("rm-trace-id"));
                        mdcTraceId.set(MDC.get("rm-trace-id"));
                    }),
                    new TransportMessageBatch(List.of(buildRecord("topic-context", 0L, "record-context")), new TestTransportAcknowledgment())
            );

            awaitAssertion(() -> {
                assertThat(ttlTraceId.get()).isEqualTo("ttl-consume-1");
                assertThat(mdcTraceId.get()).isEqualTo("mdc-consume-1");
            });
        } finally {
            TTLContext.clear();
            MDC.clear();
            executor.shutdownNow();
        }
    }

    @Test
    void shouldPropagateTtlAndMdcToClaimLeaseRenewTask() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            CountDownLatch renewObserved = new CountDownLatch(1);
            AtomicReference<String> ttlTraceId = new AtomicReference<>();
            AtomicReference<String> mdcTraceId = new AtomicReference<>();

            when(digestGenerator.deserialize("record-lease-context", TestPayload.class))
                    .thenReturn(buildMessage("topic-lease-context", "digest-lease-context", new TestPayload("ORD-LC", "lease")));
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(new ConsumerMessageRecord("msg-lease-context", "digest-lease-context", "message-lease-context",
                            "topic-lease-context", 0, "group-lease-context", 0L, "ORD-LC", java.time.Instant.now()));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-lease-context", "digest-lease-context", "message-lease-context",
                            "topic-lease-context", 0, "group-lease-context", 0L,
                            "TYPE", "DEFAULT", "0", "OK", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenReturn(new ConsumerOffsetRecord("topic-lease-context-0-group-lease-context", "topic-lease-context", 0,
                            "group-lease-context", 1L, null, java.time.Instant.now(), java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            when(consumerStateStore.renewConsumerMessageClaim(anyString(), anyString(), any())).thenAnswer(invocation -> {
                ttlTraceId.set(TTLContext.get("rm-lease-trace-id"));
                mdcTraceId.set(MDC.get("rm-lease-trace-id"));
                renewObserved.countDown();
                return true;
            });
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);

            TTLContext.put("rm-lease-trace-id", "ttl-lease-1");
            MDC.put("rm-lease-trace-id", "mdc-lease-1");
            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-lease-context", "topic-lease-context", "group-lease-context", message -> awaitLatch(renewObserved)),
                    new TransportMessageBatch(List.of(buildRecord("topic-lease-context", 0L, "record-lease-context")),
                            new TestTransportAcknowledgment())
            );

            assertThat(ttlTraceId.get()).isEqualTo("ttl-lease-1");
            assertThat(mdcTraceId.get()).isEqualTo("mdc-lease-1");
        } finally {
            TTLContext.clear();
            MDC.clear();
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRestoreTraceScopeFromTransportAttributesBeforeHandling() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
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
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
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
    void shouldMarkConsumerClaimFailedWhenBusinessHandlerFails() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-handle-fail", TestPayload.class))
                    .thenReturn(buildMessage("topic-handle-fail", "digest-handle-fail", new TestPayload("ORD-H", "fail")));
            ConsumerMessageRecord consumerMessageRecord = new ConsumerMessageRecord(
                    "digest-handle-fail-topic-handle-fail-group-handle-fail",
                    "digest-handle-fail",
                    "message-handle-fail",
                    "topic-handle-fail",
                    0,
                    "group-handle-fail",
                    0L,
                    "ORD-H",
                    java.time.Instant.now()
            );
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(consumerMessageRecord);
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-handle-fail", "digest-handle-fail", "message-handle-fail",
                            "topic-handle-fail", 0, "group-handle-fail", 0L,
                            "TYPE", "DEFAULT", "reliable-message.handle", "boom", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "processRecord",
                    buildListener("listener-handle-fail", "topic-handle-fail", "group-handle-fail", message -> {
                        throw new IllegalStateException("boom");
                    }),
                    new TransportMessageRecord("topic-handle-fail", 0, 0L, null, "record-handle-fail", Map.of())
            );

            verify(consumerStateStore).markConsumerMessageFailed(eq(consumerMessageRecord.id()), anyString());
            verify(consumerStateStore).saveConsumerWorkRecord(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepConsumeFailureBlockedUnderParkAndAdvancePolicy() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-consume-fail", TestPayload.class))
                    .thenReturn(buildMessage("topic-consume-fail", "digest-consume-fail", new TestPayload("ORD-CF", "consume-fail")));
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenReturn(new ConsumerWorkRecord("work-consume-fail", "digest-consume-fail", "message-consume-fail",
                            "topic-consume-fail", 0, "group-consume-fail", 0L,
                            "TYPE", "DEFAULT", "reliable-message.consume", "claim-store-down", "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            org.mockito.Mockito.doThrow(new IllegalStateException("claim-store-down"))
                    .when(consumerStateStore).tryClaimConsumerMessageRecord(any(), any());
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-consume-fail", "topic-consume-fail", "group-consume-fail",
                            ConsumerFailurePolicy.PARK_AND_ADVANCE,
                            message -> {
                                throw new IllegalStateException("boom");
                            }),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-consume-fail", 0L, "record-consume-fail")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                verify(consumerStateStore, never()).saveConsumerParkedRecord(any());
                verify(consumerStateStore, never()).parkConsumerMessageRecord(any());
                verify(consumerStateStore, never()).saveOffset(any());
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldAckRecordWhenBusinessSucceededButConfirmPersistenceFailed() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-confirm-fail", TestPayload.class))
                    .thenReturn(buildMessage("topic-confirm-fail", "digest-confirm-fail", new TestPayload("ORD-C", "confirm-fail")));
            ConsumerMessageRecord consumerMessageRecord = new ConsumerMessageRecord(
                    "digest-confirm-fail-topic-confirm-fail-group-confirm-fail",
                    "digest-confirm-fail",
                    "message-confirm-fail",
                    "topic-confirm-fail",
                    0,
                    "group-confirm-fail",
                    0L,
                    "ORD-C",
                    java.time.Instant.now()
            );
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(consumerMessageRecord);
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenAnswer(invocation -> new ConsumerWorkRecord("work-confirm-fail", "digest-confirm-fail", "message-confirm-fail",
                            "topic-confirm-fail", 0, "group-confirm-fail", 0L,
                            "TYPE", "DEFAULT", invocation.getArgument(7, String.class), invocation.getArgument(8, String.class),
                            "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                    .thenReturn(new ConsumerOffsetRecord("topic-confirm-fail-0-group-confirm-fail", "topic-confirm-fail", 0,
                            "group-confirm-fail", 1L, null, java.time.Instant.now(), java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            when(consumerStateStore.markConsumerMessageConsumed(eq(consumerMessageRecord.id()), anyString()))
                    .thenThrow(new IllegalStateException("confirm-down"));
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            java.util.concurrent.atomic.AtomicBoolean invoked = new java.util.concurrent.atomic.AtomicBoolean(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-confirm-fail", "topic-confirm-fail", "group-confirm-fail", message -> invoked.set(true)),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-confirm-fail", 0L, "record-confirm-fail")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(invoked.get()).isTrue();
                assertThat(acknowledgment.acknowledgedAll()).isTrue();
                verify(consumerStateStore).saveOffset(any());
                verify(consumerStateStore, never()).markConsumerMessageFailed(anyString());
                verify(consumerStateStore).saveConsumerWorkRecord(org.mockito.ArgumentMatchers.argThat(record ->
                        "reliable-message.consume-confirm".equals(record.code())));
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldKeepAckBlockedWhenClaimOwnerLostAfterBusinessSucceeded() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-owner-lost", TestPayload.class))
                    .thenReturn(buildMessage("topic-owner-lost", "digest-owner-lost", new TestPayload("ORD-CL", "owner-lost")));
            ConsumerMessageRecord consumerMessageRecord = new ConsumerMessageRecord(
                    "digest-owner-lost-topic-owner-lost-group-owner-lost",
                    "digest-owner-lost",
                    "message-owner-lost",
                    "topic-owner-lost",
                    0,
                    "group-owner-lost",
                    0L,
                    "ORD-CL",
                    java.time.Instant.now()
            );
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                    .thenReturn(consumerMessageRecord);
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                    .thenAnswer(invocation -> new ConsumerWorkRecord("work-owner-lost", "digest-owner-lost", "message-owner-lost",
                            "topic-owner-lost", 0, "group-owner-lost", 0L,
                            "TYPE", "DEFAULT", invocation.getArgument(7, String.class), invocation.getArgument(8, String.class),
                            "{}", java.time.Instant.now(), 1, java.time.Instant.now()));
            stubClaimResult(consumerStateStore, ConsumerMessageClaimResult.ACQUIRED);
            when(consumerStateStore.markConsumerMessageConsumed(eq(consumerMessageRecord.id()), anyString())).thenReturn(false);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);
            TestTransportAcknowledgment acknowledgment = new TestTransportAcknowledgment();
            java.util.concurrent.atomic.AtomicBoolean invoked = new java.util.concurrent.atomic.AtomicBoolean(false);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "handleBatch",
                    buildListener("listener-owner-lost", "topic-owner-lost", "group-owner-lost", message -> invoked.set(true)),
                    new TransportMessageBatch(
                            List.of(buildRecord("topic-owner-lost", 0L, "record-owner-lost")),
                            acknowledgment
                    )
            );

            awaitAssertion(() -> {
                assertThat(invoked.get()).isTrue();
                assertThat(acknowledgment.acknowledgedAll()).isFalse();
                assertThat(acknowledgment.indexes()).isEmpty();
                verify(consumerStateStore).markConsumerMessageConsumed(eq(consumerMessageRecord.id()), anyString());
                verify(consumerStateStore, never()).saveOffset(any());
                verify(consumerStateStore).saveConsumerWorkRecord(org.mockito.ArgumentMatchers.argThat(record ->
                        "reliable-message.claim-owner-lost".equals(record.code())));
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldPersistConsumerWorkRecordWhenDecodeFails() {
        ExecutorService executor = newBusinessExecutor();
        try {
            ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
            ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            when(digestGenerator.deserialize("record-decode-fail", TestPayload.class))
                    .thenThrow(new IllegalArgumentException("bad-json"));
            ConsumerWorkRecord decodeFailWorkRecord = new ConsumerWorkRecord(
                    "work-decode-fail",
                    "",
                    "",
                    "topic-decode-fail",
                    0,
                    "group-decode-fail",
                    0L,
                    "",
                    "",
                    "reliable-message.decode",
                    "反序列化消费消息失败",
                    "record-decode-fail",
                    java.time.Instant.now(),
                    1,
                    java.time.Instant.now()
            );
            when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString(), anyString()))
                    .thenReturn(decodeFailWorkRecord);
            ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(consumerStateStore, executor, 1, digestGenerator, recordFactory);

            ReflectionTestUtils.invokeMethod(
                    orchestrator,
                    "processRecord",
                    buildListener("listener-decode-fail", "topic-decode-fail", "group-decode-fail", message -> { }),
                    new TransportMessageRecord("topic-decode-fail", 0, 0L, null, "record-decode-fail", Map.of())
            );

            verify(recordFactory).buildRawConsumerWorkRecord(
                    eq("topic-decode-fail"),
                    eq(0),
                    eq("group-decode-fail"),
                    eq(0L),
                    any(),
                    anyInt(),
                    eq("reliable-message.decode"),
                    eq("反序列化消费消息失败"),
                    eq("record-decode-fail")
            );
            verify(consumerStateStore).saveConsumerWorkRecord(decodeFailWorkRecord);
            verify(consumerStateStore, never()).tryClaimConsumerMessageRecord(any(), any());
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
    void shouldPreferLatestAckedCommitLedgerWhenOffsetRecordLaggedBehind() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        TransportTopicPartition topicPartition = new TransportTopicPartition("topic-ledger", 0);
        Instant now = Instant.now();
        ConsumerOffsetRecord storedOffset = new ConsumerOffsetRecord("topic-ledger-0-group-ledger", "topic-ledger", 0,
                "group-ledger", 5L, null, now, now);
        ConsumerCommitRecord latestAckedCommit = new ConsumerCommitRecord("commit-ledger", "topic-ledger", 0,
                "group-ledger", 7L, null, ConsumerCommitState.ACKED, now, now, now, null);
        when(consumerStateStore.findOffset("topic-ledger", 0, "group-ledger")).thenReturn(Optional.of(storedOffset));
        when(consumerStateStore.findLatestAckedConsumerCommit("topic-ledger", 0, "group-ledger"))
                .thenReturn(Optional.of(latestAckedCommit));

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
        TestSeekableConsumer consumer = new TestSeekableConsumer();

        onPartitionsAssigned.invoke(rebalanceListener, consumer, List.of(topicPartition), "group-ledger");

        assertThat(consumer.seekPartition).isEqualTo(topicPartition);
        assertThat(consumer.seekPosition.offset()).isEqualTo(7L);
    }

    @Test
    void shouldUseCursorInCommitLedgerIdWhenOffsetIsMissing() throws Exception {
        ConsumerRuntimeOrchestrator orchestrator = newOrchestrator(
                mock(ConsumerStateStore.class),
                newBusinessExecutor(),
                1,
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class)
        );
        try {
            Method buildCommitRecord = ConsumerRuntimeOrchestrator.class.getDeclaredMethod(
                    "buildConsumerCommitRecord",
                    String.class,
                    TransportTopicPartition.class,
                    org.dw.reliablemessage.core.transport.TransportConsumerPosition.class
            );
            buildCommitRecord.setAccessible(true);
            TransportTopicPartition topicPartition = new TransportTopicPartition("topic-cursor-ledger", 0);

            ConsumerCommitRecord first = (ConsumerCommitRecord) buildCommitRecord.invoke(orchestrator,
                    "group-cursor-ledger",
                    topicPartition,
                    new org.dw.reliablemessage.core.transport.TransportConsumerPosition(null, "cursor-a"));
            ConsumerCommitRecord second = (ConsumerCommitRecord) buildCommitRecord.invoke(orchestrator,
                    "group-cursor-ledger",
                    topicPartition,
                    new org.dw.reliablemessage.core.transport.TransportConsumerPosition(null, "cursor-b"));
            ConsumerCommitRecord retrySameCursor = (ConsumerCommitRecord) buildCommitRecord.invoke(orchestrator,
                    "group-cursor-ledger",
                    topicPartition,
                    new org.dw.reliablemessage.core.transport.TransportConsumerPosition(null, "cursor-a"));

            assertThat(first.id()).isNotEqualTo(second.id());
            assertThat(first.id()).isNotEqualTo(retrySameCursor.id());
            assertThat(first.id()).contains("cursor-");
            assertThat(second.id()).contains("cursor-");
        } finally {
            ((ExecutorService) ReflectionTestUtils.getField(orchestrator, "businessExecutor")).shutdownNow();
        }
    }

    @Test
    void shouldUseProcessIndependentCommitLedgerIdForSameCursorAfterRestart() throws Exception {
        ConsumerRuntimeOrchestrator firstOrchestrator = newOrchestrator(
                mock(ConsumerStateStore.class),
                newBusinessExecutor(),
                1,
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class)
        );
        ConsumerRuntimeOrchestrator restartedOrchestrator = newOrchestrator(
                mock(ConsumerStateStore.class),
                newBusinessExecutor(),
                1,
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class)
        );
        try {
            Method buildCommitRecord = ConsumerRuntimeOrchestrator.class.getDeclaredMethod(
                    "buildConsumerCommitRecord",
                    String.class,
                    TransportTopicPartition.class,
                    org.dw.reliablemessage.core.transport.TransportConsumerPosition.class
            );
            buildCommitRecord.setAccessible(true);
            TransportTopicPartition topicPartition = new TransportTopicPartition("topic-cursor-ledger", 0);
            org.dw.reliablemessage.core.transport.TransportConsumerPosition position =
                    new org.dw.reliablemessage.core.transport.TransportConsumerPosition(null, "cursor-a");

            ConsumerCommitRecord first = (ConsumerCommitRecord) buildCommitRecord.invoke(firstOrchestrator,
                    "group-cursor-ledger",
                    topicPartition,
                    position);
            ConsumerCommitRecord afterRestart = (ConsumerCommitRecord) buildCommitRecord.invoke(restartedOrchestrator,
                    "group-cursor-ledger",
                    topicPartition,
                    position);

            assertThat(first.id()).isNotEqualTo(afterRestart.id());
        } finally {
            ((ExecutorService) ReflectionTestUtils.getField(firstOrchestrator, "businessExecutor")).shutdownNow();
            ((ExecutorService) ReflectionTestUtils.getField(restartedOrchestrator, "businessExecutor")).shutdownNow();
        }
    }

    @Test
    void shouldReturnUnsupportedWhenTransportHandleDoesNotSupportPauseResume() {
        MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
        MessageTransportConsumerHandle handle = mock(MessageTransportConsumerHandle.class);
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ExecutorService executor = newBusinessExecutor();
        try {
            when(consumerBinder.bind(any(), any(), any())).thenReturn(List.of(handle));
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of());
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    consumerBinder,
                    consumerStateStore,
                    digestGenerator,
                    recordFactory,
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(60),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    ReliableMessageTraceContextBridge.NO_OP
            );
            orchestrator.start(new org.dw.reliablemessage.core.listener.ListenerRegistry(
                    List.of(buildListener("listener-no-control", "topic-no-control", "group-no-control", message -> { }))
            ));

            ConsumerControlResult result = orchestrator.pauseListener("listener-no-control");

            assertThat(result.status()).isEqualTo(ConsumerControlResult.Status.UNSUPPORTED);
            assertThat(result.message()).isEqualTo("listener-pause-resume-unsupported");
            verify(handle, never()).pause();
            orchestrator.stop();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldPauseAndResumeWhenTransportHandleSupportsControl() {
        MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
        MessageTransportConsumerHandle handle = mock(MessageTransportConsumerHandle.class);
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ExecutorService executor = newBusinessExecutor();
        try {
            when(consumerBinder.bind(any(), any(), any())).thenReturn(List.of(handle));
            when(handle.supportsPauseResume()).thenReturn(true);
            when(consumerStateStore.findDueConsumerRetryRecords(any(), anyInt())).thenReturn(List.of());
            ConsumerRuntimeOrchestrator orchestrator = new ConsumerRuntimeOrchestrator(
                    consumerBinder,
                    consumerStateStore,
                    digestGenerator,
                    recordFactory,
                    executor,
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(60),
                    1,
                    ReliableMessageObservationCollector.NO_OP,
                    ReliableMessageTraceContextBridge.NO_OP
            );
            orchestrator.start(new org.dw.reliablemessage.core.listener.ListenerRegistry(
                    List.of(buildListener("listener-control", "topic-control", "group-control", message -> { }))
            ));

            ConsumerControlResult paused = orchestrator.pauseListener("listener-control");
            ConsumerControlResult resumed = orchestrator.resumeListener("listener-control");

            assertThat(paused.status()).isEqualTo(ConsumerControlResult.Status.OK);
            assertThat(resumed.status()).isEqualTo(ConsumerControlResult.Status.OK);
            verify(handle).pause();
            verify(handle).resume();
            orchestrator.stop();
        } finally {
            executor.shutdownNow();
        }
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

    private void stubClaimResult(ConsumerStateStore consumerStateStore, ConsumerMessageClaimResult claimResult) {
        when(consumerStateStore.tryClaimConsumerMessageRecord(any(), any())).thenReturn(claimResult);
        when(consumerStateStore.findBlockingConsumerBlockRecord(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(Optional.empty());
        when(consumerStateStore.markConsumerMessageConsumed(anyString(), anyString())).thenReturn(true);
        when(consumerStateStore.markConsumerMessageFailed(anyString(), anyString())).thenReturn(true);
        when(consumerStateStore.renewConsumerMessageClaim(anyString(), anyString(), any())).thenReturn(true);
        when(consumerStateStore.handoffConsumerMessageToRetry(any())).thenReturn(true);
        when(consumerStateStore.parkConsumerMessageRecord(anyString(), anyString(), any())).thenReturn(true);
        when(consumerStateStore.markConsumerBlockRetryExhausted(anyString(), any())).thenReturn(true);
    }

    private void stubDefaultRecordFactories(ReliableMessageRecordFactory recordFactory) {
        when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                .thenAnswer(invocation -> {
                    ReliableMessage<?> message = invocation.getArgument(0, ReliableMessage.class);
                    return new ConsumerMessageRecord(
                            "msg-" + invocation.getArgument(4, Long.class),
                            message.getDigest(),
                            message.getHeader() == null ? "" : message.getHeader().messageId(),
                            invocation.getArgument(1, String.class),
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, Long.class),
                            message.getMessageKey(),
                            java.time.Instant.now()
                    );
                });
        when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    ReliableMessage<?> message = invocation.getArgument(0, ReliableMessage.class);
                    return new ConsumerWorkRecord(
                            "work-" + invocation.getArgument(4, Long.class),
                            message.getDigest(),
                            message.getHeader() == null ? "" : message.getHeader().messageId(),
                            invocation.getArgument(1, String.class),
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, Long.class),
                            message.getType(),
                            message.getSubtype(),
                            invocation.getArgument(7, String.class),
                            invocation.getArgument(8, String.class),
                            "{}",
                            java.time.Instant.now(),
                            1,
                            java.time.Instant.now()
                    );
                });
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
        when(recordFactory.buildConsumerParkedRecord(any(), anyString(), anyString(), anyInt(), anyString(), any(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    ReliableMessage<?> message = invocation.getArgument(0, ReliableMessage.class);
                    return new ConsumerParkedRecord(
                            message.getDigest() + "-parked",
                            invocation.getArgument(1, String.class),
                            message.getDigest(),
                            message.getHeader() == null ? "" : message.getHeader().messageId(),
                            invocation.getArgument(2, String.class),
                            invocation.getArgument(3, Integer.class),
                            invocation.getArgument(4, String.class),
                            invocation.getArgument(5, Long.class),
                            invocation.getArgument(6, String.class),
                            message.getMessageKey(),
                            message.getType(),
                            message.getSubtype(),
                            invocation.getArgument(7, String.class),
                            invocation.getArgument(8, String.class),
                            "{}",
                            invocation.getArgument(9, String.class),
                            invocation.getArgument(10, String.class),
                            "",
                            null,
                            ConsumerParkedStatus.PARKED,
                            null,
                            java.time.Instant.now()
                        );
                });
        when(recordFactory.buildRawConsumerParkedRecord(anyString(), anyString(), anyInt(), anyString(), any(), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> new ConsumerParkedRecord(
                        invocation.getArgument(0, String.class) + "-parked",
                        invocation.getArgument(1, String.class),
                        invocation.getArgument(6, String.class),
                        invocation.getArgument(7, String.class),
                        invocation.getArgument(0, String.class),
                        invocation.getArgument(2, Integer.class),
                        invocation.getArgument(3, String.class),
                        invocation.getArgument(4, Long.class),
                        invocation.getArgument(5, String.class),
                        invocation.getArgument(8, String.class),
                        invocation.getArgument(9, String.class),
                        invocation.getArgument(10, String.class),
                        invocation.getArgument(11, String.class),
                        invocation.getArgument(12, String.class),
                        invocation.getArgument(13, String.class),
                        invocation.getArgument(14, String.class),
                        invocation.getArgument(15, String.class),
                        "",
                        null,
                        ConsumerParkedStatus.PARKED,
                        null,
                        java.time.Instant.now()
                ));
    }

    @SuppressWarnings("unchecked")
    private ConsumerRuntimeOrchestrator newOrchestrator(ConsumerStateStore consumerStateStore,
                                                        ExecutorService executor,
                                                        int batchCommitSize,
                                                        ReliableMessageDigestGenerator digestGenerator,
                                                        ReliableMessageRecordFactory recordFactory) {
        MessageTransportConsumerBinder consumerBinder = mock(MessageTransportConsumerBinder.class);
        when(consumerStateStore.renewConsumerRetry(anyString(), anyString(), any())).thenReturn(true);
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
        return buildListener(id, topic, group, ConsumerFailurePolicy.BLOCK, invoker);
    }

    private RegisteredListener buildListener(String id,
                                             String topic,
                                             String group,
                                             ConsumerFailurePolicy failurePolicy,
                                             org.dw.reliablemessage.core.listener.ListenerInvoker invoker) {
        return buildListener(id, topic, group, failurePolicy, ConsumerRetryOptions.defaults(), invoker);
    }

    private RegisteredListener buildListener(String id,
                                             String topic,
                                             String group,
                                             ConsumerFailurePolicy failurePolicy,
                                             ConsumerRetryOptions retryOptions,
                                             org.dw.reliablemessage.core.listener.ListenerInvoker invoker) {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler-" + id, TestPayload.class)
                .id(id)
                .topic(topic)
                .group(group)
                .timeout(Duration.ofSeconds(5))
                .failurePolicy(failurePolicy)
                .retryOptions(retryOptions)
                .build();
        return new RegisteredListener(definition, invoker);
    }

    private TransportMessageRecord buildRecord(String topic, long offset, String value) {
        return new TransportMessageRecord(topic, 0, offset, null, value, java.util.Map.of());
    }

    private ConsumerRetryRecord buildRetryRecord(String id,
                                                 String claimId,
                                                 String listenerId,
                                                 String topic,
                                                 String groupId,
                                                 String payload,
                                                 int attempt,
                                                 int maxAttempts) {
        java.time.Instant now = java.time.Instant.now();
        return new ConsumerRetryRecord(
                id,
                claimId,
                listenerId,
                topic,
                0,
                groupId,
                0L,
                "KEY-" + id,
                "digest-" + id,
                "message-" + id,
                payload,
                java.util.Map.of(),
                attempt,
                maxAttempts,
                now.minusSeconds(1),
                "reliable-message.handle",
                "boom",
                ConsumerRetryState.WAITING,
                "",
                null,
                now,
                now
        );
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

    private void awaitLatch(CountDownLatch latch) {
        try {
            boolean completed = latch.await(2, TimeUnit.SECONDS);
            assertThat(completed).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interruptedException);
        }
    }

    private void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private List<String> commitLedgerInvocationSequence(ConsumerStateStore consumerStateStore) {
        return org.mockito.Mockito.mockingDetails(consumerStateStore)
                .getInvocations()
                .stream()
                .map(invocation -> invocation.getMethod().getName())
                .filter(methodName -> methodName.equals("saveConsumerCommitRecord")
                        || methodName.equals("markConsumerCommitAcked")
                        || methodName.equals("saveOffset")
                        || methodName.equals("markConsumerCommitOffsetSaved"))
                .toList();
    }

    private static final class TestTransportAcknowledgment implements TransportAcknowledgment {

        private final java.util.List<Integer> indexes = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final AtomicReference<String> ackThreadName = new AtomicReference<>();
        private volatile boolean acknowledgedAll;
        private volatile Runnable onAcknowledge = () -> {
        };

        @Override
        public void acknowledgeAll() {
            acknowledgedAll = true;
            onAcknowledge.run();
        }

        @Override
        public boolean supportsPrefixAcknowledge() {
            return true;
        }

        @Override
        public void acknowledgePrefix(int index) {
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

    private static class TestMessageTransportConsumerHandle implements MessageTransportConsumerHandle {

        private volatile boolean running;

        @Override
        public void start() {
            running = true;
        }

        @Override
        public void stop() {
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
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
