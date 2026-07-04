package org.dw.reliablemessage.core.compensation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.DeadMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import quick.start.boot.core.context.TTLContext;

/**
 * 补偿服务测试。
 */
class ReliableMessageCompensationServiceTest {

    @Test
    void shouldSkipDispatchingRecordWhenScanningCandidates() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(new ProcessingMessageRecord(
                "digest-1",
                "biz-digest-1",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.READY,
                ProcessingMessageRecord.STATE_DISPATCHING,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now(),
                Instant.now().minusSeconds(3)
        )));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofSeconds(1),
                1,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore, never()).updateProcessingRecord(org.mockito.ArgumentMatchers.any());
        verify(producerLogStore, never()).saveDeadRecord(org.mockito.ArgumentMatchers.any());
        verify(producerLogStore, never()).deleteProcessingRecord(anyString());
        verifyNoInteractions(dispatcher);
        verify(executionLock).unlock("lock-a");
    }

    @Test
    void shouldMoveToDeadWhenRetryTimesReachConfiguredMaximum() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        DeadMessageRecord deadRecord = new DeadMessageRecord(
                "digest-dead",
                null,
                "message-1",
                "message-1",
                "topic-a",
                null,
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                true,
                ReliableMessageStatus.DEAD,
                "{\"topic\":\"topic-a\"}",
                Instant.now(),
                Instant.now().minusSeconds(10)
        );
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-dead",
                "biz-digest-dead",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                1,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(recordFactory.buildDeadRecord(org.mockito.ArgumentMatchers.any())).thenReturn(deadRecord);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                1,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore).saveDeadRecord(deadRecord);
        verify(producerLogStore).deleteProcessingRecord("digest-dead");
        verifyNoInteractions(dispatcher);
    }

    @Test
    void shouldMoveToDeadWhenPublisherSnapshotRetryTimesReached() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        DeadMessageRecord deadRecord = new DeadMessageRecord(
                "digest-snapshot-dead",
                null,
                "message-1",
                "message-1",
                "topic-a",
                null,
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                true,
                ReliableMessageStatus.DEAD,
                "{\"topic\":\"topic-a\"}",
                Instant.now(),
                Instant.now().minusSeconds(10)
        );
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-snapshot-dead",
                "biz-digest-snapshot-dead",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                1,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Duration.ofMinutes(1),
                Duration.ofMinutes(10),
                1,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(recordFactory.buildDeadRecord(org.mockito.ArgumentMatchers.any())).thenReturn(deadRecord);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                5,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore).saveDeadRecord(deadRecord);
        verify(producerLogStore).deleteProcessingRecord("digest-snapshot-dead");
        verifyNoInteractions(dispatcher);
    }

    @Test
    void shouldSkipReadyRecordUntilPublisherSnapshotReadyDelayExpires() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-ready-snapshot",
                "biz-digest-ready-snapshot",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.READY,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Duration.ofMinutes(30),
                Duration.ofMinutes(60),
                3,
                Instant.now().minusSeconds(20),
                Instant.now().minus(Duration.ofMinutes(10))
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(60),
                5,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore, never()).tryUpdateProcessingRecord(any(), any());
        verifyNoInteractions(dispatcher);
    }

    @Test
    void shouldPropagateRetryFailureStateWhenResendCompletesWithFailureResult() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-retry",
                "biz-digest-retry",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(producerLogStore.findProcessingRecord("digest-retry")).thenReturn(Optional.of(candidate.withRetryStatus(1)));
        when(dispatcher.resend(org.mockito.ArgumentMatchers.any()))
                .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.failure("digest-retry", "send-fail", "boom")));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                3,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore).tryUpdateProcessingRecord(eq(candidate), org.mockito.ArgumentMatchers.argThat(record ->
                record.status() == ReliableMessageStatus.COMPENSATE
                        && ProcessingMessageRecord.STATE_DISPATCHING.equals(record.state())
                        && record.retryTimes() == 1));
        verify(producerLogStore).updateProcessingRecord(org.mockito.ArgumentMatchers.argThat(record ->
                record.status() == ReliableMessageStatus.FAIL
                        && ProcessingMessageRecord.STATE_WAITING_COMPENSATION.equals(record.state())));
    }

    @Test
    void shouldMarkRetryFailedWhenResendThrowsSynchronously() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-retry-sync",
                "biz-digest-retry-sync",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(producerLogStore.findProcessingRecord("digest-retry-sync")).thenReturn(Optional.of(candidate.withRetryStatus(1)));
        when(dispatcher.resend(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("sync-retry-boom"));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                3,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        org.assertj.core.api.Assertions.assertThatThrownBy(service::scanAndCompensate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sync-retry-boom");
        verify(producerLogStore).updateProcessingRecord(org.mockito.ArgumentMatchers.argThat(record ->
                record.status() == ReliableMessageStatus.FAIL
                        && ProcessingMessageRecord.STATE_WAITING_COMPENSATION.equals(record.state())));
    }

    @Test
    void shouldSkipRetryWhenStaleSnapshotCanNotBePromoted() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-stale",
                "biz-digest-stale",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(false);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                3,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verifyNoInteractions(dispatcher);
        verify(producerLogStore, never()).findProcessingRecord("digest-stale");
    }

    @Test
    void shouldStopScanningWhenCompensationLockLeaseIsLost() throws Exception {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord first = new ProcessingMessageRecord(
                "digest-lock-1",
                "biz-digest-lock-1",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY-1",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        ProcessingMessageRecord second = new ProcessingMessageRecord(
                "digest-lock-2",
                "biz-digest-lock-2",
                "message-2",
                0,
                "message-2",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY-2",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(false);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(first, second));
        when(producerLogStore.tryUpdateProcessingRecord(eq(first), any())).thenAnswer(invocation -> {
            Thread.sleep(80L);
            return true;
        });
        when(producerLogStore.tryUpdateProcessingRecord(eq(second), any())).thenReturn(true);
        when(dispatcher.resend(any())).thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success("digest-lock-1", 0, 1L)));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                3,
                20,
                Duration.ofMillis(100),
                Duration.ofMillis(60),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        org.assertj.core.api.Assertions.assertThatThrownBy(service::scanAndCompensate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("锁租约已失效");
        verify(dispatcher, org.mockito.Mockito.times(1)).resend(any());
        verify(producerLogStore, never()).tryUpdateProcessingRecord(eq(second), any());
    }

    @Test
    void shouldPropagateTtlAndMdcToCompensationLeaseRenewTask() throws Exception {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord(
                "digest-renew-context",
                "biz-digest-renew-context",
                "message-renew-context",
                0,
                "message-renew-context",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(20)
        );
        CountDownLatch renewObserved = new CountDownLatch(1);
        AtomicReference<String> ttlTraceId = new AtomicReference<>();
        AtomicReference<String> mdcTraceId = new AtomicReference<>();

        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenAnswer(invocation -> {
            ttlTraceId.set(TTLContext.get("rm-compensation-trace-id"));
            mdcTraceId.set(MDC.get("rm-compensation-trace-id"));
            renewObserved.countDown();
            return true;
        });
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(eq(candidate), any())).thenAnswer(invocation -> {
            org.assertj.core.api.Assertions.assertThat(renewObserved.await(2, TimeUnit.SECONDS)).isTrue();
            return true;
        });
        when(dispatcher.resend(any())).thenReturn(CompletableFuture.completedFuture(
                ReliableMessageSendResult.success("digest-renew-context", 0, 1L)));
        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                3,
                20,
                Duration.ofMillis(100),
                Duration.ofMillis(60),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        TTLContext.put("rm-compensation-trace-id", "ttl-compensation-1");
        MDC.put("rm-compensation-trace-id", "mdc-compensation-1");
        try {
            service.scanAndCompensate();

            org.assertj.core.api.Assertions.assertThat(ttlTraceId.get()).isEqualTo("ttl-compensation-1");
            org.assertj.core.api.Assertions.assertThat(mdcTraceId.get()).isEqualTo("mdc-compensation-1");
        } finally {
            TTLContext.clear();
            MDC.clear();
        }
    }
}
