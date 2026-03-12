package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.common.support.NettyProperties.ConnectionProperties.ConnectionMode;
import org.dw.netty.common.support.NettyProperties.ConnectionProperties.StorageType;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionDirectory;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.management.CrossNodeMessageRouter;
import org.dw.netty.core.management.DefaultConnectionService;
import org.dw.netty.core.management.LocalChannelRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 连接配置组合测试。
 * <p>
 * 验证连接层已完全收口到组合式服务接口，不再向主路径暴露历史兼容门面 Bean。
 */
class ConnectionConfigurationCompositionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(LocalConnectionConfiguration.class, ConnectionConfiguration.class);

    @Test
    void shouldExposeOnlyComposedConnectionServicesInLocalMode() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(DefaultConnectionService.class);
            assertThat(context).hasSingleBean(ConnectionRegistrationService.class);
            assertThat(context).hasSingleBean(ConnectionMessagingService.class);
            assertThat(context).hasSingleBean(LocalChannelRegistry.class);
            assertThat(context).hasSingleBean(ConnectionDirectory.class);
            assertThat(context).hasSingleBean(ConnectionAliasRegistry.class);
            assertThat(context).hasSingleBean(CrossNodeMessageRouter.class);
            assertThat(context).doesNotHaveBean("distributedConnectionManager");
            assertThat(context.getBean(ConnectionRegistrationService.class))
                    .isSameAs(context.getBean(DefaultConnectionService.class));
            assertThat(context.getBean(ConnectionMessagingService.class))
                    .isSameAs(context.getBean(DefaultConnectionService.class));
        });
    }

    @Test
    void shouldStillUseComposedServiceWhenRedisModeLacksTemplate() {
        new ApplicationContextRunner()
                .withUserConfiguration(RedisFallbackConfiguration.class, ConnectionConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(DefaultConnectionService.class);
                    assertThat(context).hasSingleBean(ConnectionRegistrationService.class);
                    assertThat(context).hasSingleBean(ConnectionMessagingService.class);
                    assertThat(context).hasSingleBean(ConnectionDirectory.class);
                    assertThat(context).hasSingleBean(ConnectionAliasRegistry.class);
                    assertThat(context).doesNotHaveBean("distributedConnectionManager");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class LocalConnectionConfiguration {

        @Bean
        NettyProperties nettyProperties() {
            return new NettyProperties();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class RedisFallbackConfiguration {

        @Bean
        NettyProperties nettyProperties() {
            NettyProperties nettyProperties = new NettyProperties();
            nettyProperties.getConnection().setMode(ConnectionMode.DISTRIBUTED);
            nettyProperties.getConnection().setStorageType(StorageType.REDIS);
            return nettyProperties;
        }
    }
}
