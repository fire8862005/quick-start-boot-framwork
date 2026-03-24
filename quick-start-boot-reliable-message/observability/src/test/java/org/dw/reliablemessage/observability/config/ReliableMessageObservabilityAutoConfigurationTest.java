package org.dw.reliablemessage.observability.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.observation.ObservationRegistry;

import org.dw.observability.autoconfigure.QuickMdcSupport;
import org.dw.observability.autoconfigure.QuickObservabilityAutoConfiguration;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.autoconfigure.ReliableMessageCommonAutoConfiguration;
import org.dw.reliablemessage.observability.MicrometerReliableMessageObservationCollector;
import org.dw.reliablemessage.observability.ReliableMessageOpsEndpoint;
import org.dw.reliablemessage.observability.ReliableMessageOpsService;
import org.dw.reliablemessage.observability.OpenTelemetryReliableMessageTraceContextBridge;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * reliable-message 领域可观测性自动装配测试。
 */
class ReliableMessageObservabilityAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
                    JacksonAutoConfiguration.class,
                    ReliableMessageCommonAutoConfiguration.class,
                    QuickObservabilityAutoConfiguration.class,
                    ReliableMessageObservabilityAutoConfiguration.class
            ));

    @Test
    void shouldCreateCollectorAndHealthContributor() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ReliableMessageObservationCollector.class);
            assertThat(context).hasSingleBean(MeterBinder.class);
            assertThat(context).hasBean("reliableMessage");
            assertThat(context.getBean("reliableMessage")).isInstanceOf(HealthContributor.class);
            assertThat(context).hasSingleBean(QuickMdcSupport.class);
            assertThat(context).hasSingleBean(ObservationRegistry.class);
        });
    }

    @Test
    void shouldRespectReliableMessageObservabilitySwitch() {
        contextRunner.withPropertyValues("quick.reliable-message.observability.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(ReliableMessageObservationCollector.class);
                    assertThat(context).hasSingleBean(ReliableMessageTraceContextBridge.class);
                    assertThat(context.getBean(ReliableMessageTraceContextBridge.class))
                            .isSameAs(ReliableMessageTraceContextBridge.NO_OP);
                });
    }

    @Test
    void shouldPreferOpenTelemetryTraceBridgeInsteadOfCommonNoopBridge() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ReliableMessageTraceContextBridge.class);
            assertThat(context.getBean(ReliableMessageTraceContextBridge.class))
                    .isInstanceOf(OpenTelemetryReliableMessageTraceContextBridge.class);
        });
    }

    @Test
    void shouldStillCreateCollectorWhenPlatformObservabilityIsDisabled() {
        contextRunner.withUserConfiguration(FallbackObservabilityInfrastructureConfiguration.class)
                .withPropertyValues("quick.observability.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageObservationCollector.class);
                    assertThat(context).doesNotHaveBean(QuickMdcSupport.class);
                });
    }

    @Test
    void shouldRespectLogCorrelationFlagWhenUsingFallbackQuickMdcSupport() {
        contextRunner.withUserConfiguration(FallbackObservabilityInfrastructureConfiguration.class)
                .withPropertyValues(
                        "quick.observability.enabled=false",
                        "quick.observability.log-correlation-enabled=false"
                )
                .run(context -> {
                    ReliableMessageObservationCollector collector = context.getBean(ReliableMessageObservationCollector.class);
                    MicrometerReliableMessageObservationCollector typedCollector =
                            (MicrometerReliableMessageObservationCollector) collector;
                    QuickMdcSupport mdcSupport = (QuickMdcSupport) ReflectionTestUtils.getField(typedCollector, "mdcSupport");
                    assertThat(mdcSupport).isNotNull();
                    assertThat(ReflectionTestUtils.getField(mdcSupport, "enabled")).isEqualTo(false);
                });
    }

    @Test
    void shouldCreateOpsEndpointOnlyWhenExplicitlyEnabled() {
        contextRunner.withPropertyValues("quick.reliable-message.ops.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ReliableMessageOpsService.class);
                    assertThat(context).hasSingleBean(ReliableMessageOpsEndpoint.class);
                });

        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(ReliableMessageOpsService.class);
            assertThat(context).doesNotHaveBean(ReliableMessageOpsEndpoint.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class FallbackObservabilityInfrastructureConfiguration {

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        ObservationRegistry observationRegistry() {
            return ObservationRegistry.create();
        }
    }
}
