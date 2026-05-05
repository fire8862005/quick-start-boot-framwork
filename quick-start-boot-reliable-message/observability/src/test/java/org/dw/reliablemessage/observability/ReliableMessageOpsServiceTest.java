package org.dw.reliablemessage.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.autoconfigure.ReliableMessageBusinessExecutor;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.autoconfigure.ReliableMessageProperties;
import org.dw.reliablemessage.core.consumer.ConsumerControlResult;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerInvoker;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 运维止血服务测试。
 */
class ReliableMessageOpsServiceTest {

    @Test
    void shouldPauseAndResumeCurrentInstanceListener() {
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        when(orchestrator.pauseListener("listener-a")).thenReturn(ConsumerControlResult.ok("listener-paused"));
        when(orchestrator.resumeListener("listener-a")).thenReturn(ConsumerControlResult.ok("listener-resumed"));
        ReliableMessageOpsService service = newService(
                provider(orchestrator),
                provider(mock(ReliableMessageListenerRegistrar.class)),
                emptyProvider(),
                emptyProvider(),
                emptyProvider(),
                emptyProvider(),
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class),
                ReliableMessageTraceContextBridge.NO_OP,
                provider(ReliableMessageObservationCollector.NO_OP),
                properties()
        );

        assertThat(service.pauseListener("listener-a")).containsEntry("status", "ok");
        assertThat(service.resumeListener("listener-a")).containsEntry("status", "ok");
    }

    @Test
    void shouldExposeUnsupportedPauseResumeResult() {
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        when(orchestrator.pauseListener("listener-a"))
                .thenReturn(ConsumerControlResult.unsupported("listener-pause-resume-unsupported"));
        ReliableMessageOpsService service = newService(
                provider(orchestrator),
                provider(mock(ReliableMessageListenerRegistrar.class)),
                emptyProvider(),
                emptyProvider(),
                emptyProvider(),
                emptyProvider(),
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class),
                ReliableMessageTraceContextBridge.NO_OP,
                provider(ReliableMessageObservationCollector.NO_OP),
                properties()
        );

        assertThat(service.pauseListener("listener-a"))
                .containsEntry("status", "unsupported")
                .containsEntry("message", "listener-pause-resume-unsupported");
    }

    @Test
    void shouldReplayParkedMessageAndMarkReplayed() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        org.dw.reliablemessage.api.model.ReliableMessage<TestPayload> replayMessage = buildMessage();
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        RegisteredListener listener = buildRegisteredListener(ignored -> { });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.renewParkedReplay(eq("parked-1"), any(), any())).thenReturn(true);
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(consumerStateStore.completeParkedReplay(eq("parked-1"), eq("claim-1"), any(), any())).thenReturn(true);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(replayMessage);
        when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenReturn(new ConsumerWorkRecord("work-1", "digest-1", "message-1", "topic-a", 0, "group-a", 1L,
                        "TYPE", "DEFAULT", "reliable-message.parked-replay", "parked-replay-success", "{}",
                        Instant.now(), 1, Instant.now()));

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties()
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "ok");
        verify(consumerStateStore).completeParkedReplay(eq("parked-1"), eq("claim-1"), any(), any());
        verify(consumerStateStore, never()).markConsumerMessageConsumed("claim-1");
        verify(consumerStateStore, never()).markParkedRecordReplayed(eq("parked-1"), any(), any());
        verify(observationCollector).recordParkedReplay("kafka", "topic-a", "TYPE", "DEFAULT");
    }

    @Test
    void shouldFailReplayWhenParkedClaimCannotBeCompletedAtomically() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        org.dw.reliablemessage.api.model.ReliableMessage<TestPayload> replayMessage = buildMessage();
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        RegisteredListener listener = buildRegisteredListener(ignored -> { });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.renewParkedReplay(eq("parked-1"), any(), any())).thenReturn(true);
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(consumerStateStore.completeParkedReplay(eq("parked-1"), eq("claim-1"), any(), any())).thenReturn(false);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(replayMessage);

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties()
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "fail")
                .containsEntry("message", "parked-record-replay-failed");
        verify(consumerStateStore).completeParkedReplay(eq("parked-1"), eq("claim-1"), any(), any());
        verify(consumerStateStore).releaseParkedReplay(eq("parked-1"), any());
        verify(consumerStateStore, never()).markConsumerMessageConsumed("claim-1");
        verify(consumerStateStore, never()).markParkedRecordReplayed(eq("parked-1"), any(), any());
    }

    @Test
    void shouldKeepParkedWhenReplayFails() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        RegisteredListener listener = buildRegisteredListener(message -> {
            throw new IllegalStateException("boom");
        });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(buildMessage());
        when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(new ConsumerWorkRecord("work-2", "", "", "topic-a", 0, "group-a", 1L,
                        "", "", "reliable-message.parked-replay", "parked-replay-fail", "{}",
                        Instant.now(), 1, Instant.now()));

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties()
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "fail");
        verify(consumerStateStore).releaseParkedReplay(eq("parked-1"), any());
        verify(consumerStateStore, never()).markParkedRecordReplayed(eq("parked-1"), any(), any());
        verify(observationCollector).recordParkedReplayFail("kafka", "topic-a", "TYPE", "DEFAULT");
    }

    @Test
    void shouldRenewReplayLeaseWhileHandlerIsStillRunning() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        CountDownLatch renewed = new CountDownLatch(1);
        AtomicInteger renewCount = new AtomicInteger();
        RegisteredListener listener = buildRegisteredListener(message -> {
            if (!renewed.await(1, TimeUnit.SECONDS)) {
                throw new IllegalStateException("lease-not-renewed");
            }
        });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.renewParkedReplay(eq("parked-1"), any(), any())).thenAnswer(invocation -> {
            renewCount.incrementAndGet();
            renewed.countDown();
            return true;
        });
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(consumerStateStore.completeParkedReplay(eq("parked-1"), eq("claim-1"), any(), any())).thenReturn(true);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(buildMessage());
        when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenReturn(new ConsumerWorkRecord("work-3", "digest-1", "message-1", "topic-a", 0, "group-a", 1L,
                        "TYPE", "DEFAULT", "reliable-message.parked-replay", "parked-replay-success", "{}",
                        Instant.now(), 1, Instant.now()));

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties(Duration.ofMillis(60))
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "ok");
        assertThat(renewCount.get()).isGreaterThan(0);
        verify(consumerStateStore, atLeastOnce()).renewParkedReplay(eq("parked-1"), any(), any());
    }

    @Test
    void shouldFailReplayWhenLeaseWasLostDuringHandlerExecution() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        CountDownLatch renewed = new CountDownLatch(1);
        RegisteredListener listener = buildRegisteredListener(message -> {
            if (!renewed.await(1, TimeUnit.SECONDS)) {
                throw new IllegalStateException("lease-not-renewed");
            }
        });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.renewParkedReplay(eq("parked-1"), any(), any())).thenAnswer(invocation -> {
            renewed.countDown();
            return false;
        });
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(buildMessage());
        when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(new ConsumerWorkRecord("work-4", "", "", "topic-a", 0, "group-a", 1L,
                        "", "", "reliable-message.parked-replay", "parked-replay-fail", "{}",
                        Instant.now(), 1, Instant.now()));

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties(Duration.ofMillis(60))
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "fail");
        verify(consumerStateStore, never()).markConsumerMessageConsumed("claim-1");
        verify(consumerStateStore, never()).markParkedRecordReplayed(eq("parked-1"), any(), any());
        verify(consumerStateStore).releaseParkedReplay(eq("parked-1"), any());
        verify(observationCollector).recordParkedReplayFail("kafka", "topic-a", "TYPE", "DEFAULT");
    }

    @Test
    void shouldFailReplayWhenLeaseRenewThrows() throws Exception {
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageObservationCollector observationCollector = mock(ReliableMessageObservationCollector.class);
        ConsumerParkedRecord parkedRecord = buildParkedRecord();
        CountDownLatch renewalAttempted = new CountDownLatch(1);
        RegisteredListener listener = buildRegisteredListener(message -> {
            if (!renewalAttempted.await(1, TimeUnit.SECONDS)) {
                throw new IllegalStateException("lease-renew-not-attempted");
            }
            Thread.sleep(80L);
        });
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new ListenerRegistry(List.of(listener)));
        when(consumerStateStore.findParkedRecord("parked-1")).thenReturn(Optional.of(parkedRecord));
        when(consumerStateStore.tryAcquireParkedReplay(eq("parked-1"), any(), any(), any())).thenReturn(true);
        when(consumerStateStore.renewParkedReplay(eq("parked-1"), any(), any())).thenAnswer(invocation -> {
            renewalAttempted.countDown();
            throw new IllegalStateException("mongo-down");
        });
        when(consumerStateStore.isConsumed("digest-1", "topic-a", "group-a")).thenReturn(false);
        when(digestGenerator.deserialize("{}", TestPayload.class)).thenReturn(buildMessage());
        when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(), anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(new ConsumerWorkRecord("work-5", "", "", "topic-a", 0, "group-a", 1L,
                        "", "", "reliable-message.parked-replay", "parked-replay-fail", "{}",
                        Instant.now(), 1, Instant.now()));

        ReliableMessageOpsService service = newService(
                emptyProvider(),
                provider(registrar),
                emptyProvider(),
                provider(consumerStateStore),
                emptyProvider(),
                emptyProvider(),
                digestGenerator,
                recordFactory,
                ReliableMessageTraceContextBridge.NO_OP,
                provider(observationCollector),
                properties(Duration.ofMillis(60))
        );

        Map<String, Object> result = service.replayParked("parked-1");

        assertThat(result).containsEntry("status", "fail");
        verify(consumerStateStore, never()).markConsumerMessageConsumed("claim-1");
        verify(consumerStateStore, never()).markParkedRecordReplayed(eq("parked-1"), any(), any());
        verify(consumerStateStore).releaseParkedReplay(eq("parked-1"), any());
        verify(observationCollector).recordParkedReplayFail("kafka", "topic-a", "TYPE", "DEFAULT");
    }

    @Test
    void shouldExposeCurrentStateAndParkedQuery() {
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ConsumerStateStore consumerStateStore = mock(ConsumerStateStore.class);
        ReliableMessageBusinessExecutor executor = mock(ReliableMessageBusinessExecutor.class);
        when(orchestrator.listenerSnapshots()).thenReturn(List.of(
                new ConsumerRuntimeOrchestrator.ListenerRuntimeSnapshot("listener-a", true, false, 2, true, 1, null)
        ));
        when(producerLogStore.countProcessingBacklog()).thenReturn(5L);
        when(producerLogStore.countCompensationBacklog()).thenReturn(2L);
        when(executor.getQueueSize()).thenReturn(7);
        when(executor.getActiveCount()).thenReturn(3);
        when(executor.getPoolSize()).thenReturn(4);
        when(executor.getRejectedCount()).thenReturn(1L);
        when(consumerStateStore.findParkedRecords(any())).thenReturn(List.of(buildParkedRecord()));

        ReliableMessageOpsService service = newService(
                provider(orchestrator),
                emptyProvider(),
                emptyProvider(),
                provider(consumerStateStore),
                provider(producerLogStore),
                provider(executor),
                mock(ReliableMessageDigestGenerator.class),
                mock(ReliableMessageRecordFactory.class),
                ReliableMessageTraceContextBridge.NO_OP,
                provider(ReliableMessageObservationCollector.NO_OP),
                properties()
        );

        assertThat(service.currentState()).containsEntry("status", "ok");
        assertThat(service.queryParked("digest-1", null, null, "PARKED", 20)).containsEntry("status", "ok");
    }

    private ReliableMessageOpsService newService(
            ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider,
            ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
            ObjectProvider<ReliableMessageCompensationService> compensationServiceProvider,
            ObjectProvider<ConsumerStateStore> consumerStateStoreProvider,
            ObjectProvider<ProducerLogStore> producerLogStoreProvider,
            ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider,
            ReliableMessageDigestGenerator digestGenerator,
            ReliableMessageRecordFactory recordFactory,
            ReliableMessageTraceContextBridge traceContextBridge,
            ObjectProvider<ReliableMessageObservationCollector> observationCollectorProvider,
            ReliableMessageProperties properties) {
        return new ReliableMessageOpsService(
                orchestratorProvider,
                listenerRegistrarProvider,
                compensationServiceProvider,
                consumerStateStoreProvider,
                producerLogStoreProvider,
                businessExecutorProvider,
                digestGenerator,
                recordFactory,
                traceContextBridge,
                observationCollectorProvider,
                properties
        );
    }

    private ReliableMessageProperties properties() {
        return properties(Duration.ofMinutes(5));
    }

    private ReliableMessageProperties properties(Duration replayLockTimeout) {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getOps().setReplayLockTimeout(replayLockTimeout);
        return properties;
    }

    private ConsumerParkedRecord buildParkedRecord() {
        return new ConsumerParkedRecord(
                "parked-1",
                "claim-1",
                "digest-1",
                "message-1",
                "topic-a",
                0,
                "group-a",
                1L,
                "listener-a",
                "ORD-1",
                "TYPE",
                "DEFAULT",
                "reliable-message.handle",
                "boom",
                "{}",
                "",
                "",
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
                Instant.now()
        );
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<TestPayload> buildMessage() {
        org.dw.reliablemessage.api.model.ReliableMessage<TestPayload> message =
                org.dw.reliablemessage.api.model.ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", new TestPayload("ORD-1"));
        message.setDigest("digest-1");
        message.setHeader(new org.dw.reliablemessage.api.model.ReliableMessageHeader(
                "message-1",
                "message-1",
                "source",
                "127.0.0.1",
                Instant.now()
        ));
        return message;
    }

    private RegisteredListener buildRegisteredListener(ListenerInvoker invoker) {
        org.dw.reliablemessage.api.listener.ListenerDefinition definition =
                org.dw.reliablemessage.api.listener.ListenerDefinition.forHandler("handler-a", TestPayload.class)
                        .id("listener-a")
                        .topic("topic-a")
                        .group("group-a")
                        .build();
        return new RegisteredListener(definition, invoker);
    }

    private <T> ObjectProvider<T> provider(T value) {
        return new FixedObjectProvider<>(value);
    }

    private <T> ObjectProvider<T> emptyProvider() {
        return new FixedObjectProvider<>(null);
    }

    private record TestPayload(String orderNo) {
    }

    private static final class FixedObjectProvider<T> implements ObjectProvider<T> {

        private final T value;

        private FixedObjectProvider(T value) {
            this.value = value;
        }

        @Override
        public T getObject(Object... args) {
            return value;
        }

        @Override
        public T getIfAvailable() {
            return value;
        }

        @Override
        public T getIfUnique() {
            return value;
        }

        @Override
        public T getObject() {
            return value;
        }
    }
}
