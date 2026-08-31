package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.junit.jupiter.api.RepeatedTest;

class ConsumerRuntimeConcurrencyTest {

    @RepeatedTest(5)
    void shouldKeepAckContiguousWithoutDuplicateBusinessCallsAcrossConcurrentRuntimePaths() throws Exception {
        ExecutorService businessExecutor = Executors.newFixedThreadPool(4);
        ExecutorService callbackExecutor = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch partitionZeroStarted = new CountDownLatch(1);
            CountDownLatch releasePartitionZero = new CountDownLatch(1);
            Map<String, AtomicInteger> recordCalls = new ConcurrentHashMap<>();
            ConsumerRecordProcessor recordProcessor = mock(ConsumerRecordProcessor.class);
            when(recordProcessor.processRecord(any(), any())).thenAnswer(invocation -> {
                TransportMessageRecord record = invocation.getArgument(1);
                recordCalls.computeIfAbsent(record.payload(), unused -> new AtomicInteger()).incrementAndGet();
                if ("p0-0".equals(record.payload())) {
                    partitionZeroStarted.countDown();
                    assertThat(releasePartitionZero.await(2, TimeUnit.SECONDS)).isTrue();
                    return RecordProcessResult.HANDLE_FAIL;
                }
                return RecordProcessResult.SUCCESS;
            });
            ContiguousAckCoordinator coordinator = coordinator(recordProcessor, businessExecutor);
            RegisteredListener listener = listener("listener-concurrent", ConsumerFailurePolicy.BLOCK);
            RecordingAcknowledgment partitionZeroAck = new RecordingAcknowledgment();
            RecordingAcknowledgment partitionOneAck = new RecordingAcknowledgment();
            CompletableFuture<Void> blockedBatch = CompletableFuture
                .runAsync(
                        () -> coordinator.handleBatch(listener,
                                batch(partitionZeroAck, record("p0-0", 0, 0L), record("p0-1", 0, 1L))),
                        callbackExecutor);
            assertThat(partitionZeroStarted.await(2, TimeUnit.SECONDS)).isTrue();

            CompletableFuture<Void> successfulBatch = CompletableFuture
                .runAsync(
                        () -> coordinator.handleBatch(listener,
                                batch(partitionOneAck, record("p1-0", 1, 0L), record("p1-1", 1, 1L))),
                        callbackExecutor);
            CompletableFuture<Void> retry = CompletableFuture.runAsync(this::runRetryPath, callbackExecutor);
            CompletableFuture<Void> parkingRollback = CompletableFuture.runAsync(this::runParkingRollbackPath,
                    callbackExecutor);

            successfulBatch.get(2, TimeUnit.SECONDS);
            assertThat(partitionOneAck.acknowledgedAll).isTrue();
            assertThat(partitionZeroAck.acknowledgedAll).isFalse();
            releasePartitionZero.countDown();
            CompletableFuture.allOf(blockedBatch, retry, parkingRollback).get(3, TimeUnit.SECONDS);

            assertThat(partitionZeroAck.acknowledgedAll).isFalse();
            assertThat(partitionZeroAck.prefixIndex).isEqualTo(-1);
            assertThat(recordCalls.get("p0-0")).hasValue(1);
            assertThat(recordCalls).doesNotContainKey("p0-1");
            assertThat(recordCalls.get("p1-0")).hasValue(1);
            assertThat(recordCalls.get("p1-1")).hasValue(1);
        }
        finally {
            businessExecutor.shutdownNow();
            callbackExecutor.shutdownNow();
        }
    }

    private ContiguousAckCoordinator coordinator(ConsumerRecordProcessor recordProcessor,
            ExecutorService businessExecutor) {
        ConsumerBlockStore blockStore = mock(ConsumerBlockStore.class);
        ConsumerCommitLedger commitLedger = mock(ConsumerCommitLedger.class);
        ConsumerOffsetStore offsetStore = mock(ConsumerOffsetStore.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ConsumerLifecycleManager lifecycleManager = mock(ConsumerLifecycleManager.class);
        Map<String, ListenerRuntimeState> states = new ConcurrentHashMap<>();
        when(lifecycleManager.runtimeState(anyString()))
            .thenAnswer(invocation -> states.computeIfAbsent(invocation.getArgument(0), ListenerRuntimeState::new));
        when(blockStore.findBlockingConsumerBlockRecord(anyString(), anyString(), anyString(), anyInt()))
            .thenReturn(Optional.empty());
        when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
            .thenAnswer(invocation -> new ConsumerOffsetRecord(
                    invocation.getArgument(0) + "-" + invocation.getArgument(1) + "-" + invocation.getArgument(2),
                    invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                    invocation.getArgument(3), invocation.getArgument(4), Instant.now(), Instant.now()));
        return new ContiguousAckCoordinator(blockStore, commitLedger, offsetStore, recordFactory, businessExecutor,
                100L, 1, ReliableMessageTraceContextBridge.NO_OP, recordProcessor, lifecycleManager);
    }

    private void runRetryPath() {
        ConsumerClaimStore claimStore = mock(ConsumerClaimStore.class);
        ConsumerRetryStore retryStore = mock(ConsumerRetryStore.class);
        BusinessMessageInvoker invoker = mock(BusinessMessageInvoker.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessage<String> message = ReliableMessage.of("topic-concurrent", "TYPE", "DEFAULT", "KEY-R", "retry");
        RegisteredListener listener = listener("listener-retry-concurrent", ConsumerFailurePolicy.RETRY_THEN_BLOCK);
        Instant now = Instant.now();
        ConsumerRetryRecord retryRecord = new ConsumerRetryRecord("retry-concurrent", "claim-retry-concurrent",
                listener.definition().getId(), "topic-concurrent", 2, "group-concurrent", 0L, "KEY-R", "digest-r",
                "message-r", "retry-payload", Map.of(), 2, 3, now, "code", "result", ConsumerRetryState.WAITING, "",
                null, now, now);
        when(retryStore.tryAcquireConsumerRetry(anyString(), anyString(), any(), any())).thenReturn(true);
        when(retryStore.renewConsumerRetry(anyString(), anyString(), any())).thenReturn(true);
        when(claimStore.isConsumerMessageRetryWaiting(retryRecord.claimId())).thenReturn(true);
        when(claimStore.markConsumerMessageConsumedAfterRetry(eq(retryRecord.claimId()), any())).thenReturn(true);
        when(digestGenerator.deserialize(retryRecord.payload(), String.class)).thenReturn(message);
        ConsumerRetryProcessor retryProcessor = new ConsumerRetryProcessor(claimStore, retryStore,
                mock(ConsumerParkedStore.class), mock(ConsumerBlockStore.class), digestGenerator,
                mock(ReliableMessageRecordFactory.class), invoker, new ConsumerFailureDecisionEngine(),
                Duration.ofSeconds(5), 1, Map.of(listener.definition().getId(), listener));

        retryProcessor.processConsumerRetry(retryRecord);

        verify(invoker).invoke(listener, message);
        verify(retryStore).markConsumerRetryCompleted(eq(retryRecord.id()), anyString(), any());
    }

    private void runParkingRollbackPath() {
        ConsumerClaimStore claimStore = mock(ConsumerClaimStore.class);
        ConsumerParkedStore parkedStore = mock(ConsumerParkedStore.class);
        ConsumerWorkStore workStore = mock(ConsumerWorkStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        BusinessMessageInvoker invoker = mock(BusinessMessageInvoker.class);
        ReliableMessage<String> message = ReliableMessage.of("topic-concurrent", "TYPE", "DEFAULT", "KEY-P", "park");
        message.setDigest("digest-p");
        ConsumerMessageRecord claim = new ConsumerMessageRecord("claim-park-concurrent", "digest-p", "message-p",
                "topic-concurrent", 3, "group-concurrent", 0L, "KEY-P", Instant.now());
        ConsumerParkedRecord parkedRecord = mock(ConsumerParkedRecord.class);
        RegisteredListener listener = listener("listener-park-concurrent", ConsumerFailurePolicy.PARK_AND_ADVANCE);
        TransportMessageRecord record = record("park-payload", 3, 0L);
        when(digestGenerator.deserialize(record.payload(), String.class)).thenReturn(message);
        when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
            .thenReturn(claim);
        when(recordFactory.buildConsumerParkedRecord(any(), anyString(), anyString(), anyInt(), anyString(), anyLong(),
                anyString(), anyString(), anyString(), any(), any()))
            .thenReturn(parkedRecord);
        when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(),
                anyInt(), anyString(), anyString()))
            .thenReturn(mock(ConsumerWorkRecord.class));
        when(claimStore.tryClaimConsumerMessageRecord(any(), any())).thenReturn(ConsumerMessageClaimResult.ACQUIRED);
        when(claimStore.renewConsumerMessageClaim(anyString(), anyString(), any())).thenReturn(true);
        when(claimStore.parkConsumerMessageRecord(anyString(), anyString(), any())).thenReturn(false);
        doThrow(new ReliableMessageHandleException("park business down", new IllegalStateException("boom"), false,
                Map.of()))
            .when(invoker)
            .invoke(listener, message);
        ConsumerRecordProcessor processor = new ConsumerRecordProcessor(claimStore, parkedStore, workStore,
                mock(ConsumerRetryHandoff.class), digestGenerator, recordFactory, Duration.ofSeconds(5),
                ReliableMessageObservationCollector.NO_OP, ReliableMessageTraceContextBridge.NO_OP, invoker,
                new ConsumerFailureDecisionEngine());

        RecordProcessResult result = processor.processRecord(listener, record);

        assertThat(result).isEqualTo(RecordProcessResult.HANDLE_FAIL);
        verify(parkedStore).saveConsumerParkedRecord(parkedRecord);
        verify(parkedStore).deleteConsumerParkedRecord(any());
        verify(invoker).invoke(listener, message);
    }

    private RegisteredListener listener(String id, ConsumerFailurePolicy failurePolicy) {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler-" + id, String.class)
            .id(id)
            .topic("topic-concurrent")
            .group("group-concurrent")
            .timeout(Duration.ofSeconds(5))
            .failurePolicy(failurePolicy)
            .build();
        return new RegisteredListener(definition, ignored -> {
        });
    }

    private TransportMessageBatch batch(RecordingAcknowledgment acknowledgment, TransportMessageRecord... records) {
        return new TransportMessageBatch(List.of(records), acknowledgment);
    }

    private TransportMessageRecord record(String payload, int partition, long offset) {
        return new TransportMessageRecord("topic-concurrent", partition, offset, null, payload, Map.of());
    }

    private static final class RecordingAcknowledgment implements TransportAcknowledgment {

        private volatile boolean acknowledgedAll;

        private volatile int prefixIndex = -1;

        @Override
        public void acknowledgeAll() {
            acknowledgedAll = true;
        }

        @Override
        public boolean supportsPrefixAcknowledge() {
            return true;
        }

        @Override
        public void acknowledgePrefix(int lastIncludedIndex) {
            prefixIndex = lastIncludedIndex;
        }

    }

}
