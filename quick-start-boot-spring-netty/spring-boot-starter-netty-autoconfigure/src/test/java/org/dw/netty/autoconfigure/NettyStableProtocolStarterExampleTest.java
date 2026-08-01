package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.StringToMessageDecoder;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.RawBinaryToMessageConverter;
import org.dw.netty.api.protocol.ProtocolMessageMapperRegistry;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.handler.codec.string.StringDecoder;
import io.netty.util.concurrent.EventExecutorGroup;

class NettyStableProtocolStarterExampleTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
        .withUserConfiguration(TestInfrastructureConfiguration.class)
        .withPropertyValues("netty.server.port=0", "netty.metrics.enabled=false", "netty.health-check-enabled=false",
                "netty.logging.enabled=false");

    @Test
    void shouldStartMinimalStringProtocolExample() {
        contextRunner.withPropertyValues("netty.protocol.name=string").run(context -> {
            assertThat(context).hasBean("stringProtocolDefinition");
            assertThat(context).doesNotHaveBean("jsonProtocolDefinition");
            assertThat(context).hasSingleBean(StringDecoder.class);
            assertThat(context).hasSingleBean(StringToMessageDecoder.class);
            assertThat(context).hasSingleBean(MessageToStringEncoder.class);
            assertThat(context).hasSingleBean(StringTraceIdExtractor.class);
            assertThat(context).hasSingleBean(ProtocolDefinitionRegistry.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                .containsExactly("string");
            verify(context.getBean(NettyServer.class)).start();
        });
    }

    @Test
    void shouldStartMinimalJsonProtocolExample() {
        contextRunner.withPropertyValues("netty.protocol.name=json").run(context -> {
            assertThat(context).hasBean("jsonProtocolDefinition");
            assertThat(context).hasSingleBean(JsonToMessageDecoder.class);
            assertThat(context).hasSingleBean(MessageToJsonEncoder.class);
            assertThat(context).hasSingleBean(JsonTraceIdExtractor.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                .containsExactly("json");
            verify(context.getBean(NettyServer.class)).start();
        });
    }

    @Test
    void shouldStartMinimalProtobufProtocolExample() {
        contextRunner.withPropertyValues("netty.protocol.name=protobuf").run(context -> {
            assertThat(context).hasBean("protobufProtocolDefinition");
            assertThat(context).hasSingleBean(ProtobufTraceIdExtractor.class);
            assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
            assertThat(context).hasSingleBean(ProtobufToMessageConverter.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                .containsExactly("protobuf");
            verify(context.getBean(NettyServer.class)).start();
        });
    }

    @Test
    void shouldStartMinimalBinaryProtocolExample() {
        contextRunner.withPropertyValues("netty.protocol.name=binary").run(context -> {
            assertThat(context).hasBean("binaryProtocolDefinition");
            assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
            assertThat(context).hasSingleBean(RawBinaryToMessageConverter.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                .containsExactly("binary");
            verify(context.getBean(NettyServer.class)).start();
        });
    }

    @Test
    void shouldStartMinimalHttpProtocolExample() {
        contextRunner.withPropertyValues("netty.protocol.name=http", "netty.health-check-enabled=true").run(context -> {
            assertThat(context).hasBean("httpProtocolDefinition");
            assertThat(context).hasSingleBean(HttpTraceIdExtractor.class);
            assertThat(context).hasSingleBean(HttpServerHandler.class);
            assertThat(context).hasSingleBean(HealthCheckHandler.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                .containsExactly("http");
            verify(context.getBean(NettyServer.class)).start();
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestInfrastructureConfiguration {

        @Bean(name = "businessGroup")
        EventExecutorGroup businessGroup() {
            return Mockito.mock(EventExecutorGroup.class);
        }

        @Bean
        NettyServer nettyServer() {
            NettyServer nettyServer = Mockito.mock(NettyServer.class);
            when(nettyServer.isAutoStartup()).thenReturn(true);
            when(nettyServer.getPhase()).thenReturn(Integer.MAX_VALUE);
            return nettyServer;
        }

    }

}
