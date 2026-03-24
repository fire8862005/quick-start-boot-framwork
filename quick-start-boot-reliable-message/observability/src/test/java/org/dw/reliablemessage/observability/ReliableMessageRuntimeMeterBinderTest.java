package org.dw.reliablemessage.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.autoconfigure.ReliableMessageBusinessExecutor;
import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;

/**
 * 运行态指标绑定器测试。
 */
class ReliableMessageRuntimeMeterBinderTest {

    @Test
    void shouldExposeBusinessAndBacklogGauges() {
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        when(applicationContext.getBeansOfType(org.springframework.context.SmartLifecycle.class)).thenReturn(Map.of());
        ReliableMessageListenerRegistrar registrar = mock(ReliableMessageListenerRegistrar.class);
        when(registrar.getListenerRegistry()).thenReturn(new org.dw.reliablemessage.core.listener.ListenerRegistry(List.of()));
        ConsumerRuntimeOrchestrator orchestrator = mock(ConsumerRuntimeOrchestrator.class);
        when(orchestrator.getInFlightTaskCount()).thenReturn(3);
        when(orchestrator.getBlockedListenerCount()).thenReturn(1);
        when(orchestrator.getBlockedPartitionCount()).thenReturn(2);
        ReliableMessageBusinessExecutor executor = mock(ReliableMessageBusinessExecutor.class);
        when(executor.getQueueSize()).thenReturn(8);
        when(executor.getActiveCount()).thenReturn(4);
        when(executor.getPoolSize()).thenReturn(6);
        when(executor.getRejectedCount()).thenReturn(2L);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        when(producerLogStore.countProcessingBacklog()).thenReturn(9L);
        when(producerLogStore.countCompensationBacklog()).thenReturn(5L);

        ReliableMessageRuntimeMeterBinder binder = new ReliableMessageRuntimeMeterBinder(
                applicationContext,
                provider(registrar),
                provider(orchestrator),
                provider(executor),
                provider(producerLogStore),
                provider(mock(ReliableMessageConsumerLifecycle.class)),
                provider(mock(ReliableMessageCompensationLifecycle.class))
        );
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        binder.bindTo(meterRegistry);

        assertThat(meterRegistry.get("quick.reliable.message.business.queue.size").gauge().value()).isEqualTo(8.0D);
        assertThat(meterRegistry.get("quick.reliable.message.business.active.count").gauge().value()).isEqualTo(4.0D);
        assertThat(meterRegistry.get("quick.reliable.message.business.pool.size").gauge().value()).isEqualTo(6.0D);
        assertThat(meterRegistry.get("quick.reliable.message.business.rejected.total").gauge().value()).isEqualTo(2.0D);
        assertThat(meterRegistry.get("quick.reliable.message.consumer.blocked.listener.count").gauge().value()).isEqualTo(1.0D);
        assertThat(meterRegistry.get("quick.reliable.message.consumer.blocked.partition.count").gauge().value()).isEqualTo(2.0D);
        assertThat(meterRegistry.get("quick.reliable.message.producer.processing.backlog").gauge().value()).isEqualTo(9.0D);
        assertThat(meterRegistry.get("quick.reliable.message.compensation.backlog").gauge().value()).isEqualTo(5.0D);
    }

    private static <T> ObjectProvider<T> provider(T value) {
        return new FixedObjectProvider<>(value);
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
