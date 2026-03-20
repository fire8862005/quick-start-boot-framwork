package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.transport.kafka.KafkaReliableMessageProducerLifecycle;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * 生命周期顺序测试。
 */
class ReliableMessageLifecycleOrderTest {

    @Test
    void shouldStartAndStopLifecyclesInExpectedOrder() {
        List<String> events = new CopyOnWriteArrayList<>();
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        ReliableMessageProperties properties = new ReliableMessageProperties();
        properties.getConsumer().setAutoStartup(true);
        properties.getCompensation().setEnabled(true);
        properties.getCompensation().setScanInterval(Duration.ofSeconds(1));
        ListenerRegistry listenerRegistry = new ListenerRegistry(List.of(new RegisteredListener(
                ListenerDefinition.forHandler("handler-order", String.class)
                        .id("handler-order")
                        .topic("topic-order")
                        .group("group-order")
                        .build(),
                message -> {
                }
        )));

        ReliableMessageListenerRegistrar registrar = new ReliableMessageListenerRegistrar(
                context,
                properties,
                new KafkaConfiguredSubscriptionResolver(properties, context.getEnvironment())
        ) {
            @Override
            public void afterSingletonsInstantiated() {
                super.afterSingletonsInstantiated();
                events.add("registrar");
            }

            @Override
            public ListenerRegistry getListenerRegistry() {
                return listenerRegistry;
            }
        };

        @SuppressWarnings("unchecked")
        org.springframework.kafka.core.KafkaTemplate<String, String> kafkaTemplate = mock(org.springframework.kafka.core.KafkaTemplate.class);
        KafkaReliableMessageProducerLifecycle producerLifecycle = new KafkaReliableMessageProducerLifecycle(kafkaTemplate) {
            @Override
            public synchronized void start() {
                events.add("producer.start");
                super.start();
            }

            @Override
            public synchronized void stop() {
                events.add("producer.stop");
                super.stop();
            }
        };

        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        AtomicBoolean consumerRunning = new AtomicBoolean();
        doAnswer(invocation -> {
            consumerRunning.set(true);
            return null;
        }).when(orchestrator).start(any());
        doAnswer(invocation -> {
            consumerRunning.set(false);
            return null;
        }).when(orchestrator).stop();
        when(orchestrator.isRunning()).thenAnswer(invocation -> consumerRunning.get());
        ReliableMessageConsumerLifecycle consumerLifecycle = new ReliableMessageConsumerLifecycle(registrar, orchestrator, properties) {
            @Override
            public synchronized void start() {
                events.add("consumer.start");
                super.start();
            }

            @Override
            public synchronized void stop() {
                events.add("consumer.stop");
                super.stop();
            }
        };

        ReliableMessageCompensationService compensationService = mock(ReliableMessageCompensationService.class);
        @SuppressWarnings("unchecked")
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        @SuppressWarnings("unchecked")
        ScheduledFuture<?> scheduledFuture = mock(ScheduledFuture.class);
        doReturn(scheduledFuture).when(scheduler)
                .scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any(TimeUnit.class));
        ReliableMessageCompensationLifecycle compensationLifecycle = new ReliableMessageCompensationLifecycle(
                compensationService,
                scheduler,
                properties
        ) {
            @Override
            public synchronized void start() {
                events.add("compensation.start");
                super.start();
            }

            @Override
            public synchronized void stop() {
                events.add("compensation.stop");
                super.stop();
            }
        };

        context.registerBean(ReliableMessageListenerRegistrar.class, () -> registrar);
        context.registerBean(KafkaReliableMessageProducerLifecycle.class, () -> producerLifecycle);
        context.registerBean(ReliableMessageConsumerLifecycle.class, () -> consumerLifecycle);
        context.registerBean(ReliableMessageCompensationLifecycle.class, () -> compensationLifecycle);

        context.refresh();

        assertThat(events).containsSubsequence(
                "registrar",
                "producer.start",
                "consumer.start",
                "compensation.start"
        );

        context.close();

        assertThat(events).containsSubsequence(
                "compensation.stop",
                "consumer.stop",
                "producer.stop"
        );
    }
}
