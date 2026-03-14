package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.StringToMessageDecoder;
import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundWriteMetricsHandler;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistrar;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.util.concurrent.EventExecutorGroup;

class ProtocolSpecificAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class)
            .withPropertyValues(
                    "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false",
                    "netty.logging.enabled=false");

    @Test
    void shouldLoadStringDefinitionByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasBean("stringProtocolDefinition");
            assertThat(context).doesNotHaveBean("httpProtocolDefinition");
            assertThat(context).doesNotHaveBean("jsonProtocolDefinition");
            assertThat(context).doesNotHaveBean("protobufProtocolDefinition");
            assertThat(context).doesNotHaveBean("binaryProtocolDefinition");
            assertThat(context).hasSingleBean(StringToMessageDecoder.class);
            assertThat(context).hasSingleBean(MessageToStringEncoder.class);
            assertThat(context).hasSingleBean(StringTraceIdExtractor.class);
            assertThat(context).hasSingleBean(StringDecoder.class);
            assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
            assertThat(context).doesNotHaveBean(MessageToJsonEncoder.class);
            assertThat(context).doesNotHaveBean(JsonTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(HttpServerHandler.class);
            assertThat(context).doesNotHaveBean(HttpTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(ProtobufTraceIdExtractor.class);
            assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
            assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size()).isZero();
            assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
            assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                    .containsExactly("string");
        });
    }

    @Test
    void shouldLoadOnlyJsonBeansForJsonProtocol() {
        contextRunner
                .withPropertyValues("netty.protocol=json")
                .run(context -> {
                    assertThat(context).hasBean("jsonProtocolDefinition");
                    assertThat(context).doesNotHaveBean("stringProtocolDefinition");
                    assertThat(context).doesNotHaveBean("httpProtocolDefinition");
                    assertThat(context).doesNotHaveBean("protobufProtocolDefinition");
                    assertThat(context).doesNotHaveBean("binaryProtocolDefinition");
                    assertThat(context).hasSingleBean(StringDecoder.class);
                    assertThat(context).hasSingleBean(JsonToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToJsonEncoder.class);
                    assertThat(context).hasSingleBean(JsonTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(MessageToStringEncoder.class);
                    assertThat(context).doesNotHaveBean(StringTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size()).isZero();
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("json");

                    ProtocolDefinition definition = context.getBean("jsonProtocolDefinition", ProtocolDefinition.class);
                    ProtocolRuntimeContext runtimeContext = new ProtocolRuntimeContext(
                            null,
                            new MessageDispatchPreparationHandler(),
                            new MessageDispatcherHandler(Mockito.mock(MessageDispatchService.class)),
                            new GlobalExceptionHandler(new ProtocolDefinitionRegistry()),
                            new OutboundLoggingHandler(new NettyProperties()),
                            new OutboundExceptionHandler(),
                            Mockito.mock(OutboundWriteMetricsHandler.class),
                            null,
                            new ProtocolMessageMapperRegistry());
                    NioSocketChannel channel = new NioSocketChannel();
                    try {
                        definition.configure(channel, runtimeContext);
                        assertThat(channel.pipeline().names())
                                .containsSubsequence("lengthFieldPrepender", "messageToJsonEncoder", "outboundLoggingHandler");
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    @Test
    void shouldLoadOnlyProtobufBeansForProtobufProtocol() {
        contextRunner
                .withPropertyValues("netty.protocol=protobuf")
                .run(context -> {
                    assertThat(context).hasBean("protobufProtocolDefinition");
                    assertThat(context).doesNotHaveBean("stringProtocolDefinition");
                    assertThat(context).doesNotHaveBean("jsonProtocolDefinition");
                    assertThat(context).doesNotHaveBean("httpProtocolDefinition");
                    assertThat(context).doesNotHaveBean("binaryProtocolDefinition");
                    assertThat(context).hasSingleBean(ProtobufTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context).hasSingleBean(ProtobufToMessageConverter.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("protobuf");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({
            NettyCodecConfiguration.class,
            NettyHandlerConfiguration.class,
            NettyOutboundHandlerConfiguration.class,
            ProtocolDefinitionConfiguration.class
    })
    static class TestConfiguration {

        @Bean
        NettyProperties nettyProperties(Environment environment) {
            return Binder.get(environment)
                    .bind("netty", Bindable.of(NettyProperties.class))
                    .orElseGet(NettyProperties::new);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean(name = "businessGroup")
        EventExecutorGroup businessGroup() {
            return Mockito.mock(EventExecutorGroup.class);
        }

        @Bean(name = "nettyResolvedNodeId")
        String nettyResolvedNodeId() {
            return "node-1";
        }

        @Bean
        MessageDispatchService messageDispatchService() {
            return Mockito.mock(MessageDispatchService.class);
        }

        @Bean
        ConnectionRegistrationService connectionRegistrationService() {
            return Mockito.mock(ConnectionRegistrationService.class);
        }

        @Bean
        ConnectionAliasRegistry connectionAliasRegistry() {
            return Mockito.mock(ConnectionAliasRegistry.class);
        }

        @Bean
        ConnectionMessagingService connectionMessagingService() {
            return Mockito.mock(ConnectionMessagingService.class);
        }

        @Bean
        ProtocolDefinitionRegistry protocolDefinitionRegistry() {
            return new ProtocolDefinitionRegistry();
        }

        @Bean
        ProtocolDefinitionRegistrar protocolDefinitionRegistrar(
                ProtocolDefinitionRegistry protocolDefinitionRegistry,
                NettyProperties nettyProperties) {
            return new ProtocolDefinitionRegistrar(protocolDefinitionRegistry, nettyProperties);
        }
    }
}
