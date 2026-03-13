package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class NettyServerConfigurationTransportTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldCreateChannelInitializerWithoutOptionalTransportHandlers() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(TransportChannelConfigurator.class);
            assertThat(context).hasSingleBean(org.dw.netty.core.channel.NettyServerChannelInitializer.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(NettyServerConfiguration.class)
    static class TestConfiguration {

        @Bean
        NettyProperties nettyProperties() {
            NettyProperties properties = new NettyProperties();
            properties.setHealthCheckEnabled(false);
            properties.getLogging().setEnabled(false);
            properties.getMetrics().setEnabled(false);
            properties.getThrottle().setEnabled(false);
            return properties;
        }

        @Bean
        ProtocolDefinitionRegistry protocolDefinitionRegistry() {
            return Mockito.mock(ProtocolDefinitionRegistry.class);
        }

        @Bean
        ProtocolRuntimeContext protocolRuntimeContext() {
            return Mockito.mock(ProtocolRuntimeContext.class);
        }

        @Bean
        SimpleConnectionIdHandler simpleConnectionIdHandler() {
            return Mockito.mock(SimpleConnectionIdHandler.class);
        }

        @Bean
        IdleStateEventHandler idleStateEventHandler() {
            return Mockito.mock(IdleStateEventHandler.class);
        }
    }
}
