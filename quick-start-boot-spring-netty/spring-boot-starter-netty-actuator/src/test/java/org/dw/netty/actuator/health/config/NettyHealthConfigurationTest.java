package org.dw.netty.actuator.health.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 健康检查装配测试。
 * <p>
 * 固化默认健康指示器、业务侧覆盖以及开关关闭时的装配边界。
 */
class NettyHealthConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(NettyHealthConfiguration.class))
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldCreateDefaultHealthIndicators() {
        contextRunner.run(context -> {
            assertThat(context).hasBean("nettyServerHealthIndicator");
            assertThat(context).hasBean("nettyConnectionHealthIndicator");
            assertThat(context.getBean("nettyServerHealthIndicator")).isInstanceOf(HealthIndicator.class);
            assertThat(context.getBean("nettyConnectionHealthIndicator")).isInstanceOf(HealthIndicator.class);
        });
    }

    @Test
    void shouldAllowCustomServerHealthIndicatorOverride() {
        contextRunner
                .withUserConfiguration(CustomServerIndicatorConfiguration.class)
                .run(context -> {
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean("nettyServerHealthIndicator"))
                            .isSameAs(context.getBean("customServerHealthIndicator", HealthIndicator.class));
                });
    }

    @Test
    void shouldAllowCustomConnectionHealthIndicatorOverride() {
        contextRunner
                .withUserConfiguration(CustomConnectionIndicatorConfiguration.class)
                .run(context -> {
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean("nettyConnectionHealthIndicator"))
                            .isSameAs(context.getBean("customConnectionHealthIndicator", HealthIndicator.class));
                });
    }

    @Test
    void shouldSkipHealthIndicatorsWhenHealthCheckDisabled() {
        contextRunner
                .withPropertyValues("netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean("nettyServerHealthIndicator");
                    assertThat(context).doesNotHaveBean("nettyConnectionHealthIndicator");
                });
    }

    @Test
    void shouldRespectPerIndicatorManagementSwitch() {
        contextRunner
                .withPropertyValues(
                        "management.health.netty.enabled=false",
                        "management.health.nettyConnections.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean("nettyServerHealthIndicator");
                    assertThat(context).doesNotHaveBean("nettyConnectionHealthIndicator");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {

        @Bean
        NettyServer nettyServer() {
            return Mockito.mock(NettyServer.class);
        }

        @Bean
        ConnectionMessagingService connectionMessagingService() {
            return Mockito.mock(ConnectionMessagingService.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomServerIndicatorConfiguration {

        @Bean(name = {"nettyServerHealthIndicator", "customServerHealthIndicator"})
        HealthIndicator customServerHealthIndicator() {
            return () -> org.springframework.boot.actuate.health.Health.up()
                    .withDetail("source", "custom-server")
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomConnectionIndicatorConfiguration {

        @Bean(name = {"nettyConnectionHealthIndicator", "customConnectionHealthIndicator"})
        HealthIndicator customConnectionHealthIndicator() {
            return () -> org.springframework.boot.actuate.health.Health.up()
                    .withDetail("source", "custom-connection")
                    .build();
        }
    }
}
