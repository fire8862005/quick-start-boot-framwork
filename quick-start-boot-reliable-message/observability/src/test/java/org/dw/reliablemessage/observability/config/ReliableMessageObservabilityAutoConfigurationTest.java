package org.dw.reliablemessage.observability.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.observation.ObservationRegistry;

import org.dw.observability.autoconfigure.QuickMdcSupport;
import org.dw.observability.autoconfigure.QuickObservabilityAutoConfiguration;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.autoconfigure.ReliableMessageCommonAutoConfiguration;
import org.dw.reliablemessage.observability.OpenTelemetryReliableMessageTraceContextBridge;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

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
}
