package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportConsumerPosition;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;
import org.junit.jupiter.api.Test;

class ContiguousAckCoordinatorTest {

    @Test
    void shouldCreateDistinctCommitAttemptsForSameCursor() {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            ContiguousAckCoordinator coordinator = new ContiguousAckCoordinator(mock(ConsumerBlockStore.class),
                    mock(ConsumerCommitLedger.class), mock(ConsumerOffsetStore.class),
                    mock(ReliableMessageRecordFactory.class), executor, 100L, 1,
                    ReliableMessageTraceContextBridge.NO_OP, mock(ConsumerRecordProcessor.class),
                    mock(ConsumerLifecycleManager.class));
            TransportTopicPartition partition = new TransportTopicPartition("topic-cursor", 0);
            TransportConsumerPosition position = new TransportConsumerPosition(null, "cursor-a");

            ConsumerCommitRecord first = coordinator.buildConsumerCommitRecord("group-cursor", partition, position);
            ConsumerCommitRecord second = coordinator.buildConsumerCommitRecord("group-cursor", partition, position);

            assertThat(first.id()).contains("cursor-").isNotEqualTo(second.id());
        }
        finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldStopSamePartitionAfterRetryHandoffAndCommitOnlyItsPrefix() {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            ConsumerBlockStore blockStore = mock(ConsumerBlockStore.class);
            ConsumerCommitLedger commitLedger = mock(ConsumerCommitLedger.class);
            ConsumerOffsetStore offsetStore = mock(ConsumerOffsetStore.class);
            ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
            ConsumerRecordProcessor recordProcessor = mock(ConsumerRecordProcessor.class);
            ConsumerLifecycleManager lifecycleManager = mock(ConsumerLifecycleManager.class);
            ListenerRuntimeState runtimeState = new ListenerRuntimeState("listener-barrier");
            when(lifecycleManager.runtimeState("listener-barrier")).thenReturn(runtimeState);
            when(blockStore.findBlockingConsumerBlockRecord(anyString(), anyString(), anyString(), any()))
                .thenReturn(Optional.empty());
            when(recordProcessor.processRecord(any(), any())).thenReturn(RecordProcessResult.RETRY_HANDOFF);
            when(recordFactory.buildConsumerOffsetRecord(anyString(), anyInt(), anyString(), any(), any()))
                .thenReturn(new ConsumerOffsetRecord("offset-1", "topic-barrier", 0, "group-barrier", 1L, null,
                        Instant.now(), Instant.now()));
            ContiguousAckCoordinator coordinator = new ContiguousAckCoordinator(blockStore, commitLedger, offsetStore,
                    recordFactory, executor, 100L, 1, ReliableMessageTraceContextBridge.NO_OP, recordProcessor,
                    lifecycleManager);
            RegisteredListener listener = listener();
            RecordingAcknowledgment acknowledgment = new RecordingAcknowledgment();
            TransportMessageRecord first = new TransportMessageRecord("topic-barrier", 0, 0L, null, "first", Map.of());
            TransportMessageRecord blocked = new TransportMessageRecord("topic-barrier", 0, 1L, null, "blocked",
                    Map.of());

            coordinator.handleBatch(listener, new TransportMessageBatch(List.of(first, blocked), acknowledgment));

            verify(recordProcessor).processRecord(listener, first);
            verifyNoMoreInteractions(recordProcessor);
            assertThat(acknowledgment.prefixIndex).isZero();
            assertThat(acknowledgment.acknowledgedAll).isFalse();
        }
        finally {
            executor.shutdownNow();
        }
    }

    private RegisteredListener listener() {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler-barrier", String.class)
            .id("listener-barrier")
            .topic("topic-barrier")
            .group("group-barrier")
            .timeout(Duration.ofSeconds(5))
            .build();
        return new RegisteredListener(definition, ignored -> {
        });
    }

    private static final class RecordingAcknowledgment implements TransportAcknowledgment {

        private boolean acknowledgedAll;

        private int prefixIndex = -1;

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
