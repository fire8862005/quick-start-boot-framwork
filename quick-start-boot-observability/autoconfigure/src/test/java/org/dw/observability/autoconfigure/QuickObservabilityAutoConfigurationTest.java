package org.dw.observability.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 平台级公共可观测性自动装配测试。
 */
class QuickObservabilityAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(QuickObservabilityAutoConfiguration.class));

    @Test
    void shouldCreateDefaultMeterRegistryAndObservationRegistry() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MeterRegistry.class);
            assertThat(context).hasSingleBean(SimpleMeterRegistry.class);
            assertThat(context).hasSingleBean(ObservationRegistry.class);
            assertThat(context).hasSingleBean(QuickMdcSupport.class);
        });
    }

    @Test
    void shouldUseCustomMeterRegistryWhenProvided() {
        contextRunner.withUserConfiguration(CustomRegistryConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(MeterRegistry.class);
                    assertThat(context).doesNotHaveBean(SimpleMeterRegistry.class);
                });
    }

    @Test
    void shouldDisableLogCorrelationWhenConfigured() {
        contextRunner.withPropertyValues("quick.observability.log-correlation-enabled=false")
                .run(context -> {
                    QuickMdcSupport mdcSupport = context.getBean(QuickMdcSupport.class);
                    assertThat(mdcSupport.open(java.util.Map.of("demo", "value"))).isNotNull();
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomRegistryConfiguration {

        @Bean
        MeterRegistry customMeterRegistry() {
            return Mockito.mock(MeterRegistry.class);
        }
    }
}
