package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.util.concurrent.Executors;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.transport.kafka.KafkaReliableMessageProducerLifecycle;
import org.junit.jupiter.api.Test;

/**
 * 生命周期组件测试。
 */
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
}
