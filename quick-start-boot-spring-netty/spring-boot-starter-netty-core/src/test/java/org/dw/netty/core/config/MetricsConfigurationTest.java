package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 指标配置扩展点测试。
 * <p>
 * 固化默认指标注册表与业务自定义 MeterRegistry 的装配边界。
 */
class MetricsConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MetricsConfiguration.class))
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldCreateDefaultMeterRegistryAndMetricsHandler() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MeterRegistry.class);
            assertThat(context).hasSingleBean(SimpleMeterRegistry.class);
            assertThat(context).hasSingleBean(DuplexMetricsHandler.class);
            assertThat(context).hasBean("simpleMeterRegistry");
        });
    }

    @Test
    void shouldUseCustomMeterRegistryWhenProvided() {
        contextRunner
                .withUserConfiguration(CustomMeterRegistryConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(MeterRegistry.class);
                    assertThat(context).hasSingleBean(DuplexMetricsHandler.class);
                    assertThat(context).doesNotHaveBean("simpleMeterRegistry");
                    assertThat(context.getBean(MeterRegistry.class))
                            .isSameAs(context.getBean("customMeterRegistry", MeterRegistry.class));
                });
    }

    @Test
    void shouldSkipMetricsHandlerWhenMetricsDisabled() {
        contextRunner
                .withPropertyValues("netty.metrics.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(MeterRegistry.class);
                    assertThat(context).doesNotHaveBean(DuplexMetricsHandler.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {

        @Bean
        NettyProperties nettyProperties() {
            return new NettyProperties();
        }

        @Bean
        ConnectionMessagingService connectionMessagingService() {
            return Mockito.mock(ConnectionMessagingService.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomMeterRegistryConfiguration {

        @Bean
        MeterRegistry customMeterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
