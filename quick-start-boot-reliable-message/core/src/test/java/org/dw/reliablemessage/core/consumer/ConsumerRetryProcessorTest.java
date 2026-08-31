package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ConsumerRetryProcessorTest {

    @Test
    void shouldOrphanRetryWhenListenerNoLongerExists() {
        ConsumerRetryStore retryStore = mock(ConsumerRetryStore.class);
        ConsumerRetryProcessor processor = new ConsumerRetryProcessor(mock(ConsumerClaimStore.class), retryStore,
                mock(ConsumerParkedStore.class), mock(ConsumerBlockStore.class),
                mock(ReliableMessageDigestGenerator.class), mock(ReliableMessageRecordFactory.class),
                mock(BusinessMessageInvoker.class), new ConsumerFailureDecisionEngine(), Duration.ofSeconds(5), 10,
                Map.of());
        Instant now = Instant.now();
        ConsumerRetryRecord retryRecord = new ConsumerRetryRecord("retry-1", "claim-1", "missing-listener",
                "topic-retry", 0, "group-retry", 0L, "KEY-1", "digest-1", "message-1", "{}", Map.of(), 1, 3, now,
                "code", "result", ConsumerRetryState.WAITING, "", null, now, now);

        processor.processConsumerRetry(retryRecord);

        verify(retryStore).markConsumerRetryOrphaned(eq("retry-1"), eq("listener-not-found"), any());
    }

    @Test
    void shouldNotInvokeBusinessWhenRetryAcquireIsRejected() {
        Fixture fixture = new Fixture();
        when(fixture.retryStore.tryAcquireConsumerRetry(anyString(), anyString(), any(), any())).thenReturn(false);

        fixture.processor.processConsumerRetry(fixture.retryRecord);

        verify(fixture.businessInvoker, never()).invoke(any(), any());
        verify(fixture.claimStore, never()).isConsumerMessageRetryWaiting(anyString());
    }

    @Test
    void shouldCompleteRetryAndReleaseBlockInStableSequence() {
        Fixture fixture = new Fixture();

        fixture.processor.processConsumerRetry(fixture.retryRecord);

        InOrder sequence = inOrder(fixture.retryStore, fixture.claimStore, fixture.businessInvoker, fixture.blockStore);
        sequence.verify(fixture.retryStore).tryAcquireConsumerRetry(anyString(), anyString(), any(), any());
        sequence.verify(fixture.claimStore).isConsumerMessageRetryWaiting("claim-1");
        sequence.verify(fixture.businessInvoker).invoke(fixture.listener, fixture.message);
        sequence.verify(fixture.claimStore).markConsumerMessageConsumedAfterRetry(eq("claim-1"), any());
        sequence.verify(fixture.retryStore).markConsumerRetryCompleted(eq("retry-1"), anyString(), any());
        sequence.verify(fixture.blockStore).deleteConsumerBlockRecord("claim-1-block");
    }

    @Test
    void shouldReleaseRetryWhenConsumedTransitionLosesClaimRace() {
        Fixture fixture = new Fixture();
        when(fixture.claimStore.markConsumerMessageConsumedAfterRetry(eq("claim-1"), any())).thenReturn(false);

        fixture.processor.processConsumerRetry(fixture.retryRecord);

        verify(fixture.retryStore).releaseConsumerRetry(eq("retry-1"), anyString());
        verify(fixture.retryStore, never()).markConsumerRetryCompleted(anyString(), anyString(), any());
        verify(fixture.blockStore, never()).deleteConsumerBlockRecord(anyString());
    }

    @Test
    void shouldReleaseRetryWhenBusinessFailsAfterLeaseWasLost() {
        Fixture fixture = new Fixture(Duration.ofMillis(300));
        CountDownLatch leaseLost = new CountDownLatch(1);
        when(fixture.retryStore.renewConsumerRetry(anyString(), anyString(), any())).thenAnswer(invocation -> {
            leaseLost.countDown();
            return false;
        });
        doAnswer(invocation -> {
            assertThat(leaseLost.await(2, TimeUnit.SECONDS)).isTrue();
            throw new IllegalStateException("business down after lease loss");
        }).when(fixture.businessInvoker).invoke(fixture.listener, fixture.message);

        fixture.processor.processConsumerRetry(fixture.retryRecord);

        verify(fixture.retryStore).releaseConsumerRetry(eq("retry-1"), anyString());
        verify(fixture.retryStore, never()).rescheduleConsumerRetryRecord(any(), anyString());
    }

    @Test
    void shouldParkExhaustedRetryWithStableStoreSequence() {
        Fixture fixture = new Fixture(Duration.ofSeconds(5), ConsumerFailurePolicy.RETRY_THEN_PARK, 3, 3);
        ConsumerParkedRecord parkedRecord = mock(ConsumerParkedRecord.class);
        doAnswer(invocation -> {
            throw new IllegalStateException("retry exhausted");
        }).when(fixture.businessInvoker).invoke(fixture.listener, fixture.message);
        when(fixture.recordFactory.buildRawConsumerParkedRecord(anyString(), anyString(), anyInt(), anyString(), any(),
                anyString(), any(), anyString(), any(), any(), anyString(), anyString(), anyString(), any(), any(),
                any()))
            .thenReturn(parkedRecord);
        when(fixture.claimStore.parkConsumerMessageRecordAfterRetry(eq("claim-1"), any(), any())).thenReturn(true);

        fixture.processor.processConsumerRetry(fixture.retryRecord);

        InOrder sequence = inOrder(fixture.businessInvoker, fixture.parkedStore, fixture.claimStore, fixture.retryStore,
                fixture.blockStore);
        sequence.verify(fixture.businessInvoker).invoke(fixture.listener, fixture.message);
        sequence.verify(fixture.parkedStore).saveConsumerParkedRecord(parkedRecord);
        sequence.verify(fixture.claimStore).parkConsumerMessageRecordAfterRetry(eq("claim-1"), any(), any());
        sequence.verify(fixture.retryStore).markConsumerRetryCompleted(eq("retry-1"), anyString(), any());
        sequence.verify(fixture.blockStore).deleteConsumerBlockRecord("claim-1-block");
    }

    @Test
    void shouldIsolateRetryScanStoreFailure() {
        Fixture fixture = new Fixture();
        when(fixture.retryStore.findDueConsumerRetryRecords(any(), anyInt()))
            .thenThrow(new IllegalStateException("down"));

        fixture.processor.processDueConsumerRetries();

        verify(fixture.retryStore).findDueConsumerRetryRecords(any(), anyInt());
        verify(fixture.businessInvoker, never()).invoke(any(), any());
    }

    @Test
    void shouldAvoidDuplicateSchedulerAndCancelFutureRunsOnStop() throws Exception {
        Fixture fixture = new Fixture();
        CountDownLatch scanned = new CountDownLatch(1);
        AtomicInteger scans = new AtomicInteger();
        when(fixture.retryStore.findDueConsumerRetryRecords(any(), anyInt())).thenAnswer(invocation -> {
            scans.incrementAndGet();
            scanned.countDown();
            return List.of();
        });

        fixture.processor.start(10L);
        fixture.processor.start(10L);
        assertThat(scanned.await(2, TimeUnit.SECONDS)).isTrue();
        fixture.processor.stop();
        int scansAfterStop = scans.get();
        Thread.sleep(100L);

        assertThat(scans).hasValue(scansAfterStop);
        fixture.processor.stop();
    }

    private static final class Fixture {

        private final ConsumerClaimStore claimStore = mock(ConsumerClaimStore.class);

        private final ConsumerRetryStore retryStore = mock(ConsumerRetryStore.class);

        private final ConsumerParkedStore parkedStore = mock(ConsumerParkedStore.class);

        private final ConsumerBlockStore blockStore = mock(ConsumerBlockStore.class);

        private final ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);

        private final ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);

        private final BusinessMessageInvoker businessInvoker = mock(BusinessMessageInvoker.class);

        private final ReliableMessage<String> message = ReliableMessage.of("topic-retry", "TYPE", "DEFAULT", "KEY-1",
                "value");

        private final RegisteredListener listener;

        private final ConsumerRetryRecord retryRecord;

        private final ConsumerRetryProcessor processor;

        private Fixture() {
            this(Duration.ofSeconds(5));
        }

        private Fixture(Duration timeout) {
            this(timeout, ConsumerFailurePolicy.RETRY_THEN_BLOCK, 2, 3);
        }

        private Fixture(Duration timeout, ConsumerFailurePolicy failurePolicy, int attempt, int maxAttempts) {
            ListenerDefinition definition = ListenerDefinition.forHandler("handler-retry", String.class)
                .id("listener-retry")
                .topic("topic-retry")
                .group("group-retry")
                .timeout(timeout)
                .failurePolicy(failurePolicy)
                .build();
            listener = new RegisteredListener(definition, ignored -> {
            });
            Instant now = Instant.now();
            retryRecord = new ConsumerRetryRecord("retry-1", "claim-1", "listener-retry", "topic-retry", 0,
                    "group-retry", 0L, "KEY-1", "digest-1", "message-1", "payload", Map.of(), attempt, maxAttempts, now,
                    "code", "result", ConsumerRetryState.WAITING, "", null, now, now);
            processor = new ConsumerRetryProcessor(claimStore, retryStore, parkedStore, blockStore, digestGenerator,
                    recordFactory, businessInvoker, new ConsumerFailureDecisionEngine(), Duration.ofSeconds(5), 10,
                    Map.of("listener-retry", listener));
            when(retryStore.tryAcquireConsumerRetry(anyString(), anyString(), any(), any())).thenReturn(true);
            when(retryStore.renewConsumerRetry(anyString(), anyString(), any())).thenReturn(true);
            when(claimStore.isConsumerMessageRetryWaiting("claim-1")).thenReturn(true);
            when(claimStore.markConsumerMessageConsumedAfterRetry(eq("claim-1"), any())).thenReturn(true);
            when(digestGenerator.deserialize("payload", String.class)).thenReturn(message);
        }

    }

}
