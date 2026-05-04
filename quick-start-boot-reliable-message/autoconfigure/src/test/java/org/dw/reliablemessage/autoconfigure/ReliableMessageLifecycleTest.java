package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.transport.kafka.KafkaReliableMessageProducerLifecycle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 生命周期组件测试。
 */
@ExtendWith(OutputCaptureExtension.class)
class ReliableMessageLifecycleTest {

    @Test
    void shouldStartAndStopProducerLifecycleIdempotently() {
        @SuppressWarnings("unchecked")
        org.springframework.kafka.core.KafkaTemplate<String, String> kafkaTemplate = mock(org.springframework.kafka.core.KafkaTemplate.class);
        KafkaReliableMessageProducerLifecycle lifecycle = new KafkaReliableMessageProducerLifecycle(kafkaTemplate);
        lifecycle.start();
        lifecycle.start();
        assertThat(lifecycle.isRunning()).isTrue();
        lifecycle.stop();
        lifecycle.stop();
        verify(kafkaTemplate).flush();
        assertThat(lifecycle.isRunning()).isFalse();
        assertThat(lifecycle.getPhase()).isEqualTo(1000);
    }

    @Test
    void shouldDelegateConsumerLifecycleToOrchestrator() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getConsumer().setAutoStartup(false);
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        ListenerRegistry listenerRegistry = new ListenerRegistry(java.util.List.of(new RegisteredListener(
                ListenerDefinition.forHandler("handler-lifecycle", String.class)
                        .id("handler-lifecycle")
                        .topic("topic-lifecycle")
                        .group("group-lifecycle")
                        .build(),
                message -> {
                }
        )));
        when(registrar.getListenerRegistry()).thenReturn(listenerRegistry);
        doNothing().when(orchestrator).start(org.mockito.ArgumentMatchers.any(ListenerRegistry.class));
        ReliableMessageConsumerLifecycle lifecycle = new ReliableMessageConsumerLifecycle(registrar, orchestrator, properties);
        lifecycle.start();
        lifecycle.stop();
        verify(orchestrator).start(listenerRegistry);
        verify(orchestrator).stop();
        assertThat(lifecycle.isAutoStartup()).isFalse();
        assertThat(lifecycle.getPhase()).isEqualTo(2000);
    }

    @Test
    void shouldWarnOpsDisabledWhenParkAndAdvanceListenerRegistered(CapturedOutput output) {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        ListenerRegistry listenerRegistry = new ListenerRegistry(java.util.List.of(new RegisteredListener(
                ListenerDefinition.forHandler("handler-park", String.class)
                        .id("handler-park")
                        .topic("topic-park")
                        .group("group-park")
                        .failurePolicy(ConsumerFailurePolicy.PARK_AND_ADVANCE)
                        .build(),
                message -> {
                }
        )));
        when(registrar.getListenerRegistry()).thenReturn(listenerRegistry);
        ReliableMessageConsumerLifecycle lifecycle = new ReliableMessageConsumerLifecycle(registrar, orchestrator, properties);

        lifecycle.start();

        assertThat(output.getOut())
                .contains("PARK_AND_ADVANCE")
                .contains("quick.reliable-message.ops.enabled=false")
                .contains("/actuator/reliableMessageOps/parked")
                .contains("/actuator/reliableMessageOps/replayParked?parkedId=");
    }

    @Test
    void shouldNotWarnOpsDisabledWhenParkAndAdvanceOpsEnabled(CapturedOutput output) {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getOps().setEnabled(true);
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        ListenerRegistry listenerRegistry = new ListenerRegistry(java.util.List.of(new RegisteredListener(
                ListenerDefinition.forHandler("handler-park-enabled", String.class)
                        .id("handler-park-enabled")
                        .topic("topic-park-enabled")
                        .group("group-park-enabled")
                        .failurePolicy(ConsumerFailurePolicy.PARK_AND_ADVANCE)
                        .build(),
                message -> {
                }
        )));
        when(registrar.getListenerRegistry()).thenReturn(listenerRegistry);
        ReliableMessageConsumerLifecycle lifecycle = new ReliableMessageConsumerLifecycle(registrar, orchestrator, properties);

        lifecycle.start();

        assertThat(output.getOut()).doesNotContain("quick.reliable-message.ops.enabled=false");
    }

    @Test
    void shouldWarnWhenRetryOptionsConfiguredForNonRetryPolicy(CapturedOutput output) {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        ListenerRegistry listenerRegistry = new ListenerRegistry(java.util.List.of(new RegisteredListener(
                ListenerDefinition.forHandler("handler-retry-warning", String.class)
                        .id("handler-retry-warning")
                        .topic("topic-retry-warning")
                        .group("group-retry-warning")
                        .failurePolicy(ConsumerFailurePolicy.BLOCK)
                        .retryConfigured(true)
                        .build(),
                message -> {
                }
        )));
        when(registrar.getListenerRegistry()).thenReturn(listenerRegistry);
        ReliableMessageConsumerLifecycle lifecycle = new ReliableMessageConsumerLifecycle(registrar, orchestrator, properties);

        lifecycle.start();

        assertThat(output.getOut())
                .contains("retry")
                .contains("failurePolicy=BLOCK")
                .contains("handler-retry-warning")
                .contains("不会生效");
    }

    @Test
    void shouldExposeCompensationLifecyclePhase() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        ReliableMessageCompensationService compensationService = mock(ReliableMessageCompensationService.class);
        ReliableMessageCompensationLifecycle lifecycle = new ReliableMessageCompensationLifecycle(
                compensationService,
                Executors.newSingleThreadScheduledExecutor(),
                properties
        );
        assertThat(lifecycle.isAutoStartup()).isTrue();
        assertThat(lifecycle.getPhase()).isEqualTo(3000);
        lifecycle.stop();
    }

    @Test
    void shouldCaptureCompensationFailureWithoutStoppingScheduler() {
        ReliableMessageProperties properties = new ReliableMessageProperties();
        @SuppressWarnings("unchecked")
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        @SuppressWarnings("unchecked")
        ScheduledFuture<?> scheduledFuture = mock(ScheduledFuture.class);
        AtomicReference<Runnable> scheduledTask = new AtomicReference<>();
        ReliableMessageCompensationService compensationService = mock(ReliableMessageCompensationService.class);
        doReturn(scheduledFuture).when(scheduler)
                .scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any(TimeUnit.class));
        when(scheduledFuture.isCancelled()).thenReturn(false);
        when(scheduledFuture.isDone()).thenReturn(false);
        org.mockito.Mockito.doAnswer(invocation -> {
            scheduledTask.set(invocation.getArgument(0, Runnable.class));
            return scheduledFuture;
        }).when(scheduler).scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any(TimeUnit.class));
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).doNothing()
                .when(compensationService).scanAndCompensate();

        ReliableMessageCompensationLifecycle lifecycle = new ReliableMessageCompensationLifecycle(
                compensationService,
                scheduler,
                properties
        );

        lifecycle.start();
        scheduledTask.get().run();
        assertThat(lifecycle.isRunning()).isTrue();
        assertThat(lifecycle.getLastFailure()).isNotNull();
        assertThat(lifecycle.getLastFailure()).hasMessage("boom");

        scheduledTask.get().run();
        assertThat(lifecycle.getLastFailure()).isNull();
    }
}
