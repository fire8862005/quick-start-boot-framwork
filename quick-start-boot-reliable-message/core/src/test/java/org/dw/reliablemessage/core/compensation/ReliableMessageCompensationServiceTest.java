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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
    void shouldResumeCompensationAfterDispatchingProcessCrashed() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.COMPENSATE,
                ProcessingMessageRecord.STATE_DISPATCHING);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success(candidate.id(), 0, 1L)));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class)).scanAndCompensate();

        verify(dispatcher).resend(org.mockito.ArgumentMatchers.argThat(record -> record.retryTimes() == 2));
    }

    @Test
    void shouldCompleteArchiveAfterSuccessfulSendPersistenceWasInterrupted() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory factory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.NORMAL,
                ProcessingMessageRecord.STATE_TERMINAL);
        org.dw.reliablemessage.api.store.model.ArchivedMessageRecord archived = mock(
                org.dw.reliablemessage.api.store.model.ArchivedMessageRecord.class);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(factory.buildArchivedRecord(candidate)).thenReturn(archived);

        recoveryService(store, dispatcher, factory).scanAndCompensate();

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(store);
        order.verify(store).saveArchivedRecord(archived);
        order.verify(store).deleteProcessingRecord(candidate.id());
        verifyNoInteractions(dispatcher);
    }

    @Test
    void shouldCompleteDeadLetterAfterTerminalTransitionWasInterrupted() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory factory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.DEAD,
                ProcessingMessageRecord.STATE_TERMINAL);
        DeadMessageRecord dead = mock(DeadMessageRecord.class);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(factory.buildDeadRecord(candidate)).thenReturn(dead);

        recoveryService(store, dispatcher, factory).scanAndCompensate();

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(store);
        order.verify(store).saveDeadRecord(dead);
        order.verify(store).deleteProcessingRecord(candidate.id());
        verify(store, never()).tryUpdateProcessingRecord(any(), any());
        verifyNoInteractions(dispatcher);
    }

    @Test
    void shouldRetryTerminalCompensationRecordWithNonterminalStatus() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.COMPENSATE,
                ProcessingMessageRecord.STATE_TERMINAL);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success(candidate.id(), 0, 1L)));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class)).scanAndCompensate();

        verify(dispatcher).resend(any());
    }

    @Test
    void shouldNotRetryNormallyCompletedNonterminalRecord() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.NORMAL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class)).scanAndCompensate();

        verifyNoInteractions(dispatcher);
        verify(store, never()).tryUpdateProcessingRecord(any(), any());
    }

    @Test
    void shouldNotMoveOldNormallyCompletedRecordToDead() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-old-normal", "biz-old-normal",
                "message-old-normal", 0, "message-old-normal", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 1, false,
                ReliableMessageStatus.NORMAL, ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", null, null,
                Duration.ofSeconds(5), Duration.ofMinutes(1), 3, Instant.now().minusSeconds(120),
                Instant.now().minusSeconds(120));
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class)).scanAndCompensate();

        verifyNoInteractions(dispatcher);
        verify(store, never()).tryUpdateProcessingRecord(any(), any());
    }

    @Test
    void shouldKeepDispatchingCompensationUntilReadyResendDeadlineHasPassed() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        DistributedExecutionLock lock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Duration readyDelay = Duration.ofSeconds(5);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-deadline", "biz-deadline",
                "message-deadline", 0, "message-deadline", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 1, false,
                ReliableMessageStatus.COMPENSATE, ProcessingMessageRecord.STATE_DISPATCHING, "{}", null, null,
                readyDelay, Duration.ofMinutes(10), 3, now.minus(readyDelay), now.minusSeconds(60));
        when(lock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(lock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        ReliableMessageCompensationService service = new ReliableMessageCompensationService(store, lock, dispatcher,
                mock(ReliableMessageRecordFactory.class), "deadline-lock", Duration.ofSeconds(5), Duration.ofMinutes(1),
                3, 20, Duration.ZERO, Duration.ofSeconds(10), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP, Clock.fixed(now, ZoneOffset.UTC));

        service.scanAndCompensate();

        verifyNoInteractions(dispatcher);
        verify(store, never()).tryUpdateProcessingRecord(any(), any());
    }

    @Test
    void shouldRetryReadyRecordAtResendDeadline() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Duration readyDelay = Duration.ofSeconds(5);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-ready-deadline", "biz-ready-deadline",
                "message-ready-deadline", 0, "message-ready-deadline", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 0,
                false, ReliableMessageStatus.READY, ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", null,
                null, readyDelay, Duration.ofMinutes(1), 3, now.minusSeconds(60), now.minus(readyDelay));
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success(candidate.id(), 0, 1L)));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class), Clock.fixed(now, ZoneOffset.UTC))
            .scanAndCompensate();

        verify(dispatcher).resend(any());
    }

    @Test
    void shouldMoveReadyRecordToDeadAtDeadAfterDeadline() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageRecordFactory factory = mock(ReliableMessageRecordFactory.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Duration deadAfter = Duration.ofMinutes(1);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-ready-deadline", "biz-ready-deadline",
                "message-ready-deadline", 0, "message-ready-deadline", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 0,
                false, ReliableMessageStatus.READY, ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", null,
                null, Duration.ofSeconds(5), deadAfter, 3, now.minus(deadAfter), now.minus(deadAfter));
        DeadMessageRecord dead = mock(DeadMessageRecord.class);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(factory.buildDeadRecord(any())).thenReturn(dead);

        recoveryService(store, mock(ReliableMessageDispatcher.class), factory, Clock.fixed(now, ZoneOffset.UTC))
            .scanAndCompensate();

        verify(store).saveDeadRecord(dead);
        verify(store).deleteProcessingRecord(candidate.id());
    }

    @Test
    void shouldMoveFailedCompensationToDeadAtDeadAfterDeadline() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageRecordFactory factory = mock(ReliableMessageRecordFactory.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Duration deadAfter = Duration.ofMinutes(1);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-failed-deadline", "biz-failed-deadline",
                "message-failed-deadline", 0, "message-failed-deadline", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 0,
                false, ReliableMessageStatus.COMPENSATE, ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", null,
                null, Duration.ofSeconds(5), deadAfter, 3, now.minus(deadAfter), now.minus(deadAfter));
        DeadMessageRecord dead = mock(DeadMessageRecord.class);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(factory.buildDeadRecord(any())).thenReturn(dead);

        recoveryService(store, mock(ReliableMessageDispatcher.class), factory, Clock.fixed(now, ZoneOffset.UTC))
            .scanAndCompensate();

        verify(store).saveDeadRecord(dead);
        verify(store).deleteProcessingRecord(candidate.id());
    }

    @Test
    void shouldUseZeroRetryCountWhenFailedRecordHasNoRetryCount() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-null-retry", "biz-null-retry",
                "message-null-retry", 0, "message-null-retry", "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", null, false,
                ReliableMessageStatus.FAIL, ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{}", null, null,
                Duration.ofSeconds(5), Duration.ofMinutes(1), 1, now.minusSeconds(10), now.minusSeconds(20));
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success(candidate.id(), 0, 1L)));

        recoveryService(store, dispatcher, mock(ReliableMessageRecordFactory.class), Clock.fixed(now, ZoneOffset.UTC))
            .scanAndCompensate();

        verify(dispatcher).resend(any());
    }

    @Test
    void shouldStopRenewingLeaseAfterCompensationScanCompletes() throws Exception {
        ProducerLogStore store = mock(ProducerLogStore.class);
        DistributedExecutionLock lock = mock(DistributedExecutionLock.class);
        when(lock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(lock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(store.findCompensationCandidates(20)).thenReturn(List.of());
        ReliableMessageCompensationService service = new ReliableMessageCompensationService(store, lock,
                mock(ReliableMessageDispatcher.class), mock(ReliableMessageRecordFactory.class), "lease-close-lock",
                Duration.ofSeconds(1), Duration.ofMinutes(1), 3, 20, Duration.ZERO, Duration.ofMillis(30),
                ReliableMessageObservationCollector.NO_OP, ReliableMessageTraceContextBridge.NO_OP);

        service.scanAndCompensate();
        Thread.sleep(80L);

        verify(lock, never()).renewLock(anyString(), anyLong());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        boolean renewThreadAlive;
        do {
            renewThreadAlive = Thread.getAllStackTraces()
                .keySet()
                .stream()
                .anyMatch(thread -> thread.isAlive()
                        && thread.getName().equals("reliable-message-compensation-lock-renew"));
            if (!renewThreadAlive) {
                break;
            }
            Thread.sleep(10L);
        }
        while (System.nanoTime() < deadline);
        org.assertj.core.api.Assertions.assertThat(renewThreadAlive).isFalse();
    }

    @Test
    void shouldRestoreStoredTraceContextForCompensationRetry() {
        ProducerLogStore store = mock(ProducerLogStore.class);
        DistributedExecutionLock lock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageTraceContextBridge traceContextBridge = mock(ReliableMessageTraceContextBridge.class);
        ProcessingMessageRecord candidate = recoveryCandidate(ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION)
            .withTraceContext("00-0123456789abcdef0123456789abcdef-0123456789abcdef-01", "state=sample");
        when(lock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(lock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(store.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(store.tryUpdateProcessingRecord(eq(candidate), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success(candidate.id(), 0, 1L)));
        ReliableMessageCompensationService service = new ReliableMessageCompensationService(store, lock, dispatcher,
                mock(ReliableMessageRecordFactory.class), "trace-lock", Duration.ofSeconds(5), Duration.ofMinutes(1), 3,
                20, Duration.ZERO, Duration.ofSeconds(10), ReliableMessageObservationCollector.NO_OP,
                traceContextBridge);

        service.scanAndCompensate();

        verify(traceContextBridge, org.mockito.Mockito.atLeastOnce()).openScope(org.mockito.ArgumentMatchers
            .eq(java.util.Map.of("traceparent", candidate.traceParent(), "tracestate", candidate.traceState())));
    }

    private ProcessingMessageRecord recoveryCandidate(ReliableMessageStatus status, String state) {
        Instant old = Instant.now().minusSeconds(20);
        return new ProcessingMessageRecord("digest-recovery", "biz-recovery", "message-recovery", 0, "message-recovery",
                "topic-a", 0, 1L, "TYPE", "SUBTYPE", "KEY", 1, status == ReliableMessageStatus.DEAD, status, state,
                "{}", null, null, old, old);
    }

    private ReliableMessageCompensationService recoveryService(ProducerLogStore store,
            ReliableMessageDispatcher dispatcher, ReliableMessageRecordFactory factory) {
        return recoveryService(store, dispatcher, factory, Clock.systemUTC());
    }

    private ReliableMessageCompensationService recoveryService(ProducerLogStore store,
            ReliableMessageDispatcher dispatcher, ReliableMessageRecordFactory factory, Clock clock) {
        DistributedExecutionLock lock = mock(DistributedExecutionLock.class);
        when(lock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(lock.renewLock(anyString(), anyLong())).thenReturn(true);
        return new ReliableMessageCompensationService(store, lock, dispatcher, factory, "recovery-lock",
                Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20, Duration.ZERO, Duration.ofSeconds(10),
                ReliableMessageObservationCollector.NO_OP, ReliableMessageTraceContextBridge.NO_OP, clock);
    }

    @Test
    void shouldSkipDispatchingRecordWhenScanningCandidates() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(new ProcessingMessageRecord("digest-1",
                "biz-digest-1", "message-1", 0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 0, false,
                ReliableMessageStatus.READY, ProcessingMessageRecord.STATE_DISPATCHING, "{\"topic\":\"topic-a\"}", null,
                null, Instant.now(), Instant.now().minusSeconds(3))));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofSeconds(1), 1, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        DeadMessageRecord deadRecord = new DeadMessageRecord("digest-dead", null, "message-1", "message-1", "topic-a",
                null, null, null, "TYPE", "SUBTYPE", "KEY", true, ReliableMessageStatus.DEAD, "{\"topic\":\"topic-a\"}",
                Instant.now(), Instant.now().minusSeconds(10));
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-dead", "biz-digest-dead", "message-1",
                0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 1, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(recordFactory.buildDeadRecord(org.mockito.ArgumentMatchers.any())).thenReturn(deadRecord);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 1, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        DeadMessageRecord deadRecord = new DeadMessageRecord("digest-snapshot-dead", null, "message-1", "message-1",
                "topic-a", null, null, null, "TYPE", "SUBTYPE", "KEY", true, ReliableMessageStatus.DEAD,
                "{\"topic\":\"topic-a\"}", Instant.now(), Instant.now().minusSeconds(10));
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-snapshot-dead",
                "biz-digest-snapshot-dead", "message-1", 0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE",
                "KEY", 1, false, ReliableMessageStatus.FAIL, ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}", null, null, Duration.ofMinutes(1), Duration.ofMinutes(10), 1,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(recordFactory.buildDeadRecord(org.mockito.ArgumentMatchers.any())).thenReturn(deadRecord);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 5, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-ready-snapshot",
                "biz-digest-ready-snapshot", "message-1", 0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE",
                "KEY", 0, false, ReliableMessageStatus.READY, ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}", null, null, Duration.ofMinutes(30), Duration.ofMinutes(60), 3,
                Instant.now().minusSeconds(20), Instant.now().minus(Duration.ofMinutes(10)));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(60), 5,
                20, Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-retry", "biz-digest-retry", "message-1",
                0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(producerLogStore.findProcessingRecord("digest-retry"))
            .thenReturn(Optional.of(candidate.withRetryStatus(1)));
        when(dispatcher.resend(org.mockito.ArgumentMatchers.any())).thenReturn(CompletableFuture
            .completedFuture(ReliableMessageSendResult.failure("digest-retry", "send-fail", "boom")));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

        service.scanAndCompensate();

        verify(producerLogStore).tryUpdateProcessingRecord(eq(candidate),
                org.mockito.ArgumentMatchers.argThat(record -> record.status() == ReliableMessageStatus.COMPENSATE
                        && ProcessingMessageRecord.STATE_DISPATCHING.equals(record.state())
                        && record.retryTimes() == 1));
        verify(producerLogStore).updateProcessingRecord(
                org.mockito.ArgumentMatchers.argThat(record -> record.status() == ReliableMessageStatus.FAIL
                        && ProcessingMessageRecord.STATE_WAITING_COMPENSATION.equals(record.state())));
    }

    @Test
    void shouldMarkRetryFailedWhenResendThrowsSynchronously() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-retry-sync", "biz-digest-retry-sync",
                "message-1", 0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 0, false,
                ReliableMessageStatus.FAIL, ProcessingMessageRecord.STATE_WAITING_COMPENSATION,
                "{\"topic\":\"topic-a\"}", null, null, Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(true);
        when(producerLogStore.findProcessingRecord("digest-retry-sync"))
            .thenReturn(Optional.of(candidate.withRetryStatus(1)));
        when(dispatcher.resend(org.mockito.ArgumentMatchers.any()))
            .thenThrow(new IllegalStateException("sync-retry-boom"));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

        org.assertj.core.api.Assertions.assertThatThrownBy(service::scanAndCompensate)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("sync-retry-boom");
        verify(producerLogStore).updateProcessingRecord(
                org.mockito.ArgumentMatchers.argThat(record -> record.status() == ReliableMessageStatus.FAIL
                        && ProcessingMessageRecord.STATE_WAITING_COMPENSATION.equals(record.state())));
    }

    @Test
    void shouldSkipRetryWhenStaleSnapshotCanNotBePromoted() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-stale", "biz-digest-stale", "message-1",
                0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(candidate));
        when(producerLogStore.tryUpdateProcessingRecord(any(), any())).thenReturn(false);

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20,
                Duration.ofMillis(100), Duration.ofSeconds(1), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        ProcessingMessageRecord first = new ProcessingMessageRecord("digest-lock-1", "biz-digest-lock-1", "message-1",
                0, "message-1", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY-1", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        ProcessingMessageRecord second = new ProcessingMessageRecord("digest-lock-2", "biz-digest-lock-2", "message-2",
                0, "message-2", "topic-a", null, null, "TYPE", "SUBTYPE", "KEY-2", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(executionLock.renewLock(anyString(), anyLong())).thenReturn(false);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(first, second));
        when(producerLogStore.tryUpdateProcessingRecord(eq(first), any())).thenAnswer(invocation -> {
            Thread.sleep(80L);
            return true;
        });
        when(producerLogStore.tryUpdateProcessingRecord(eq(second), any())).thenReturn(true);
        when(dispatcher.resend(any()))
            .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success("digest-lock-1", 0, 1L)));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20,
                Duration.ofMillis(100), Duration.ofMillis(60), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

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
        ProcessingMessageRecord candidate = new ProcessingMessageRecord("digest-renew-context",
                "biz-digest-renew-context", "message-renew-context", 0, "message-renew-context", "topic-a", null, null,
                "TYPE", "SUBTYPE", "KEY", 0, false, ReliableMessageStatus.FAIL,
                ProcessingMessageRecord.STATE_WAITING_COMPENSATION, "{\"topic\":\"topic-a\"}", null, null,
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(20));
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
        when(dispatcher.resend(any())).thenReturn(
                CompletableFuture.completedFuture(ReliableMessageSendResult.success("digest-renew-context", 0, 1L)));
        ReliableMessageCompensationService service = new ReliableMessageCompensationService(producerLogStore,
                executionLock, dispatcher, recordFactory, "lock-a", Duration.ofSeconds(5), Duration.ofMinutes(1), 3, 20,
                Duration.ofMillis(100), Duration.ofMillis(60), ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP);

        TTLContext.put("rm-compensation-trace-id", "ttl-compensation-1");
        MDC.put("rm-compensation-trace-id", "mdc-compensation-1");
        try {
            service.scanAndCompensate();

            org.assertj.core.api.Assertions.assertThat(ttlTraceId.get()).isEqualTo("ttl-compensation-1");
            org.assertj.core.api.Assertions.assertThat(mdcTraceId.get()).isEqualTo("mdc-compensation-1");
        }
        finally {
            TTLContext.clear();
            MDC.clear();
        }
    }

}
