package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ConsumerLifecycleManagerTest {

    @Test
    void shouldRejectStartWithoutListenersBeforeBindingTransport() {
        MessageTransportConsumerBinder binder = mock(MessageTransportConsumerBinder.class);
        ConsumerLifecycleManager manager = new ConsumerLifecycleManager(binder, mock(ConsumerCommitLedger.class),
                mock(ConsumerOffsetStore.class), true, mock(ReliableMessageRecordFactory.class), Duration.ofSeconds(5),
                100L);

        assertThatThrownBy(() -> manager.start(new ListenerRegistry(List.of())))
            .isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("未检测到任何 reliable-message 监听器");
        verify(binder, never()).bind(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectUnavailableConsumerInfrastructureBeforeBindingTransport() {
        MessageTransportConsumerBinder binder = mock(MessageTransportConsumerBinder.class);
        ConsumerLifecycleManager manager = new ConsumerLifecycleManager(binder, mock(ConsumerCommitLedger.class),
                mock(ConsumerOffsetStore.class), false, mock(ReliableMessageRecordFactory.class), Duration.ofSeconds(5),
                100L);
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
            .id("listener-infrastructure")
            .topic("topic-infrastructure")
            .group("group-infrastructure")
            .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, ignored -> {
        })));

        assertThatThrownBy(() -> manager.start(registry)).isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("未检测到消费状态存储");
        verify(binder, never()).bind(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldPauseAndResumeThroughTransportHandle() {
        LifecycleFixture fixture = new LifecycleFixture();
        when(fixture.handle.supportsPauseResume()).thenReturn(true);
        fixture.manager.start(fixture.registry);

        ConsumerControlResult paused = fixture.manager.pauseListener("listener-lifecycle");
        ConsumerControlResult resumed = fixture.manager.resumeListener("listener-lifecycle");

        assertThat(paused.status()).isEqualTo(ConsumerControlResult.Status.OK);
        assertThat(resumed.status()).isEqualTo(ConsumerControlResult.Status.OK);
        verify(fixture.handle).pause();
        verify(fixture.handle).resume();
        fixture.manager.stop();
    }

    @Test
    void shouldStopRetryAndTransportBeforeWaitingForInFlightTask() throws Exception {
        LifecycleFixture fixture = new LifecycleFixture();
        fixture.manager.start(fixture.registry);
        CompletableFuture<Void> inFlight = new CompletableFuture<>();
        fixture.manager.trackInFlight(inFlight);

        CompletableFuture<Void> stopping = CompletableFuture.runAsync(fixture.manager::stop);
        verify(fixture.retryProcessor, org.mockito.Mockito.timeout(1_000)).stop();
        verify(fixture.handle, org.mockito.Mockito.timeout(1_000)).stop();
        assertThat(stopping.isDone()).isFalse();
        inFlight.complete(null);
        stopping.get(2, TimeUnit.SECONDS);

        InOrder stopSequence = inOrder(fixture.retryProcessor, fixture.handle);
        stopSequence.verify(fixture.retryProcessor).stop();
        stopSequence.verify(fixture.handle).stop();
        assertThat(fixture.manager.getInFlightTaskCount()).isEqualTo(1);
        fixture.manager.completeInFlight(inFlight);
        assertThat(fixture.manager.getInFlightTaskCount()).isZero();
    }

    private static final class LifecycleFixture {

        private final MessageTransportConsumerBinder binder = mock(MessageTransportConsumerBinder.class);

        private final MessageTransportConsumerHandle handle = mock(MessageTransportConsumerHandle.class);

        private final ConsumerRetryProcessor retryProcessor = mock(ConsumerRetryProcessor.class);

        private final ConsumerLifecycleManager manager = new ConsumerLifecycleManager(binder,
                mock(ConsumerCommitLedger.class), mock(ConsumerOffsetStore.class), true,
                mock(ReliableMessageRecordFactory.class), Duration.ofSeconds(5), 100L);

        private final ListenerRegistry registry;

        private LifecycleFixture() {
            ListenerDefinition definition = ListenerDefinition.forHandler("handler-lifecycle", String.class)
                .id("listener-lifecycle")
                .topic("topic-lifecycle")
                .group("group-lifecycle")
                .build();
            registry = new ListenerRegistry(List.of(new RegisteredListener(definition, ignored -> {
            })));
            when(binder.bind(any(), any(), any())).thenReturn(List.of(handle));
            manager.configure((listener, batch) -> {
            }, retryProcessor);
        }

    }

}
