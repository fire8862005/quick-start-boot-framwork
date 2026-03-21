package org.dw.reliablemessage.observability;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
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
    private final ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider;
    private final ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider;

    public ReliableMessageRuntimeMeterBinder(ApplicationContext applicationContext,
                                             ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
                                             ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider,
                                             ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider,
                                             ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider) {
        this.applicationContext = applicationContext;
        this.listenerRegistrarProvider = listenerRegistrarProvider;
        this.orchestratorProvider = orchestratorProvider;
        this.consumerLifecycleProvider = consumerLifecycleProvider;
        this.compensationLifecycleProvider = compensationLifecycleProvider;
    }

    @Override
    public void bindTo(MeterRegistry meterRegistry) {
        registerGauge(meterRegistry, ReliableMessageMetricNames.LISTENER_COUNT, this::listenerCount);
        registerGauge(meterRegistry, ReliableMessageMetricNames.INFLIGHT_COUNT, this::inflightCount);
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
