package org.dw.reliablemessage.observability.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import io.opentelemetry.api.OpenTelemetry;

import org.dw.observability.api.QuickObservabilityTagCustomizer;
import org.dw.observability.autoconfigure.QuickMdcSupport;
import org.dw.observability.autoconfigure.QuickObservabilityProperties;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.autoconfigure.ReliableMessageCompensationLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageBusinessExecutor;
import org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerLifecycle;
import org.dw.reliablemessage.autoconfigure.ReliableMessageListenerRegistrar;
import org.dw.reliablemessage.autoconfigure.ReliableMessageProperties;
import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.observability.MicrometerReliableMessageObservationCollector;
import org.dw.reliablemessage.observability.OpenTelemetryReliableMessageTraceContextBridge;
import org.dw.reliablemessage.observability.ReliableMessageHealthContributorFactory;
import org.dw.reliablemessage.observability.ReliableMessageOpsEndpoint;
import org.dw.reliablemessage.observability.ReliableMessageOpsService;
import org.dw.reliablemessage.observability.ReliableMessageRuntimeMeterBinder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * reliable-message 领域可观测性自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.dw.observability.autoconfigure.QuickObservabilityAutoConfiguration",
        "org.dw.reliablemessage.autoconfigure.ReliableMessageCommonAutoConfiguration",
        "org.dw.reliablemessage.autoconfigure.ReliableMessageProducerAutoConfiguration",
        "org.dw.reliablemessage.autoconfigure.ReliableMessageConsumerAutoConfiguration"
})
@EnableConfigurationProperties(ReliableMessageObservabilityProperties.class)
@ConditionalOnClass({MeterRegistry.class, ObservationRegistry.class})
@ConditionalOnProperty(prefix = "quick.reliable-message.observability", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReliableMessageObservabilityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ReliableMessageObservationCollector.class)
    public ReliableMessageObservationCollector reliableMessageObservationCollector(
            MeterRegistry meterRegistry,
            ObservationRegistry observationRegistry,
            Environment environment,
            ObjectProvider<QuickMdcSupport> quickMdcSupportProvider,
            ObjectProvider<QuickObservabilityTagCustomizer> tagCustomizers) {
        return new MicrometerReliableMessageObservationCollector(
                meterRegistry,
                observationRegistry,
                quickMdcSupportProvider.getIfAvailable(() -> fallbackQuickMdcSupport(environment)),
                tagCustomizers.orderedStream().toList()
        );
    }

    @Bean
    @ConditionalOnMissingBean(ReliableMessageTraceContextBridge.class)
    public ReliableMessageTraceContextBridge reliableMessageTraceContextBridge(
            ObjectProvider<OpenTelemetry> openTelemetryProvider,
            ObjectProvider<Tracer> tracerProvider,
            ObjectProvider<Propagator> propagatorProvider) {
        return new OpenTelemetryReliableMessageTraceContextBridge(
                openTelemetryProvider.getIfAvailable(() -> OpenTelemetry.noop()),
                tracerProvider.getIfAvailable(() -> Tracer.NOOP),
                propagatorProvider.getIfAvailable(() -> Propagator.NOOP)
        );
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean
    public ReliableMessageRuntimeMeterBinder reliableMessageRuntimeMeterBinder(
            ApplicationContext applicationContext,
            ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
            ObjectProvider<ConsumerRuntimeOrchestrator> orchestratorProvider,
            ObjectProvider<ReliableMessageBusinessExecutor> businessExecutorProvider,
            ObjectProvider<ProducerLogStore> producerLogStoreProvider,
            ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider,
            ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider) {
        return new ReliableMessageRuntimeMeterBinder(
                applicationContext,
                listenerRegistrarProvider,
                orchestratorProvider,
                businessExecutorProvider,
                producerLogStoreProvider,
                consumerLifecycleProvider,
                compensationLifecycleProvider
        );
    }

    @Bean(name = "reliableMessage")
    @ConditionalOnMissingBean(name = "reliableMessage")
    public HealthContributor reliableMessageHealthContributor(
            ApplicationContext applicationContext,
            ObjectProvider<ReliableMessageListenerRegistrar> listenerRegistrarProvider,
            ObjectProvider<ReliableMessageConsumerLifecycle> consumerLifecycleProvider,
            ObjectProvider<ReliableMessageCompensationLifecycle> compensationLifecycleProvider) {
        return ReliableMessageHealthContributorFactory.create(
                applicationContext,
                listenerRegistrarProvider,
                consumerLifecycleProvider,
                compensationLifecycleProvider
        );
    }

    @Bean
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    @ConditionalOnProperty(prefix = "quick.reliable-message.ops", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public ReliableMessageOpsService reliableMessageOpsService(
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

    @Bean
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    @ConditionalOnProperty(prefix = "quick.reliable-message.ops", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public ReliableMessageOpsEndpoint reliableMessageOpsEndpoint(ReliableMessageOpsService reliableMessageOpsService) {
        return new ReliableMessageOpsEndpoint(reliableMessageOpsService);
    }

    private QuickMdcSupport fallbackQuickMdcSupport(Environment environment) {
        QuickObservabilityProperties properties = Binder.get(environment)
                .bind("quick.observability", QuickObservabilityProperties.class)
                .orElseGet(QuickObservabilityProperties::new);
        return new QuickMdcSupport(properties.isLogCorrelationEnabled());
    }
}
