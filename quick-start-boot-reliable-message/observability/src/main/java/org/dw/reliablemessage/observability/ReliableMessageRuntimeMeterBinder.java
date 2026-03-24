package org.dw.reliablemessage.observability;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageBusinessExecutor;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.observability.support.ReliableMessageMetricNames;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.SmartLifecycle;

/**
 * reliable-message 运行态指标绑定器。
 */
public class ReliableMessageRuntimeMeterBinder implements MeterBinder {

    private final ApplicationContext applicationContext;
    private final ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider;
    private final ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider;
    private final ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider;
    private final ObjectProvider<ProducerLogStore> producerLogStoreProvider;
    private final ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider;
    private final ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider;

    public ReliableMessageRuntimeMeterBinder(ApplicationContext applicationContext,
                                             ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
                                             ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider,
                                             ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider,
                                             ObjectProvider<ProducerLogStore> producerLogStoreProvider,
                                             ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider,
                                             ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider) {
        this.applicationContext = applicationContext;
        this.listenerRegistrarProvider = listenerRegistrarProvider;
        this.orchestratorProvider = orchestratorProvider;
        this.businessExecutorProvider = businessExecutorProvider;
        this.producerLogStoreProvider = producerLogStoreProvider;
        this.consumerLifecycleProvider = consumerLifecycleProvider;
        this.compensationLifecycleProvider = compensationLifecycleProvider;
    }

    @Override
    public void bindTo(MeterRegistry meterRegistry) {
        registerGauge(meterRegistry, ReliableMessageMetricNames.LISTENER_COUNT, this::listenerCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.INFLIGHT_COUNT, this::inflightCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BUSINESS_QUEUE_SIZE, this::businessQueueSize);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BUSINESS_ACTIVE_COUNT, this::businessActiveCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BUSINESS_POOL_SIZE, this::businessPoolSize);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BUSINESS_REJECTED_TOTAL, this::businessRejectedTotal);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BLOCKED_LISTENER_COUNT, this::blockedListenerCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.BLOCKED_PARTITION_COUNT, this::blockedPartitionCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.PRODUCER_PROCESSING_BACKLOG, this::producerProcessingBacklog);
        registerGauge(meterRegistry, ReliableMessageMetricNames.COMPENSATION_BACKLOG, this::compensationBacklog);
        registerGauge(meterRegistry, ReliableMessageMetricNames.PRODUCER_RUNNING, this::producerRunning);
        registerGauge(meterRegistry, ReliableMessageMetricNames.CONSUMER_RUNNING, this::consumerRunning);
        registerGauge(meterRegistry, ReliableMessageMetricNames.COMPENSATION_RUNNING, this::compensationRunning);
    }

    private void registerGauge(MeterRegistry meterRegistry, String metricName, Supplier<Number> supplier) {
        Gauge.builder(metricName, supplier, valueSupplier -> {
                    Number value = valueSupplier.get();
                    return value == null ? 0.0D : value.doubleValue();
                })
                .strongReference(true)
                .register(meterRegistry);
    }

    private Number listenerCount() {
        ReliableMessageListenerRegistrar registrar = listenerRegistrarProvider.getIfAvailable();
        return registrar == null ? 0 : registrar.getListenerRegistry().size();
    }

    private Number inflightCount() {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        return orchestrator == null ? 0 : orchestrator.getInFlightTaskCount();
    }

    private Number businessQueueSize() {
        ReliableMessageBusinessExecutor executor = businessExecutorProvider.getIfAvailable();
        return executor == null ? 0 : executor.getQueueSize();
    }

    private Number businessActiveCount() {
        ReliableMessageBusinessExecutor executor = businessExecutorProvider.getIfAvailable();
        return executor == null ? 0 : executor.getActiveCount();
    }

    private Number businessPoolSize() {
        ReliableMessageBusinessExecutor executor = businessExecutorProvider.getIfAvailable();
        return executor == null ? 0 : executor.getPoolSize();
    }

    private Number businessRejectedTotal() {
        ReliableMessageBusinessExecutor executor = businessExecutorProvider.getIfAvailable();
        return executor == null ? 0 : executor.getRejectedCount();
    }

    private Number blockedListenerCount() {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        return orchestrator == null ? 0 : orchestrator.getBlockedListenerCount();
    }

    private Number blockedPartitionCount() {
        ConsumerRuntimeOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        return orchestrator == null ? 0 : orchestrator.getBlockedPartitionCount();
    }

    private Number producerProcessingBacklog() {
        ProducerLogStore producerLogStore = producerLogStoreProvider.getIfAvailable();
        return producerLogStore == null ? 0L : producerLogStore.countProcessingBacklog();
    }

    private Number compensationBacklog() {
        ProducerLogStore producerLogStore = producerLogStoreProvider.getIfAvailable();
        return producerLogStore == null ? 0L : producerLogStore.countCompensationBacklog();
    }

    private Number producerRunning() {
        SmartLifecycle lifecycle = producerLifecycle();
        return lifecycle != null && lifecycle.isRunning() ? 1 : 0;
    }

    private Number consumerRunning() {
        ReliableMessageConsumerLifecycle lifecycle = consumerLifecycleProvider.getIfAvailable();
        return lifecycle != null && lifecycle.isRunning() ? 1 : 0;
    }

    private Number compensationRunning() {
        ReliableMessageCompensationLifecycle lifecycle = compensationLifecycleProvider.getIfAvailable();
        return lifecycle != null && lifecycle.isRunning() ? 1 : 0;
    }

    private SmartLifecycle producerLifecycle() {
        List<SmartLifecycle> producerLifecycles = applicationContext.getBeansOfType(SmartLifecycle.class).values().stream()
                .filter(lifecycle -> lifecycle.getClass().getSimpleName().endsWith("ReliableMessageProducerLifecycle"))
                .toList();
        return producerLifecycles.size() == 1 ? producerLifecycles.get(0) : null;
    }
}
