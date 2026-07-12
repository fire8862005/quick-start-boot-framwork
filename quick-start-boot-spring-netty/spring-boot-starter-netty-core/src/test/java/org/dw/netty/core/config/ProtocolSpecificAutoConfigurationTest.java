package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.ProtobufMagicFrameDecoder;
import org.dw.netty.common.codec.RawBinaryDecoder;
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
import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistrar;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.api.protocol.ProtocolMessageMapperRegistry;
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
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.http.HttpObjectAggregator;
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
    void shouldApplyConfiguredStringMaxFrameLength() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol.name=string",
                        "netty.protocol.string-max-frame-length=4KB")
                .run(context -> {
                    ProtocolDefinition definition = context.getBean("stringProtocolDefinition", ProtocolDefinition.class);
                    NioSocketChannel channel = configure(definition);
                    try {
                        DelimiterBasedFrameDecoder frameDecoder =
                                (DelimiterBasedFrameDecoder) channel.pipeline().get("frameDecoder");
                        assertThat(intField(frameDecoder, "maxFrameLength")).isEqualTo(4096);
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    @Test
    void shouldLoadOnlyJsonBeansForJsonProtocol() {
        contextRunner
                .withPropertyValues("netty.protocol.name=json")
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
    void shouldApplyConfiguredJsonMaxFrameLength() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol.name=json",
                        "netty.protocol.json-max-frame-length=3KB")
                .run(context -> {
                    ProtocolDefinition definition = context.getBean("jsonProtocolDefinition", ProtocolDefinition.class);
                    NioSocketChannel channel = configure(definition);
                    try {
                        LengthFieldBasedFrameDecoder frameDecoder =
                                (LengthFieldBasedFrameDecoder) channel.pipeline().get("frameDecoder");
                        assertThat(intField(frameDecoder, "maxFrameLength")).isEqualTo(3072);
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    @Test
    void shouldLoadOnlyProtobufBeansForProtobufProtocol() {
        contextRunner
                .withPropertyValues("netty.protocol.name=protobuf")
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

    @Test
    void shouldApplyConfiguredProtobufMaxFrameLength() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol.name=protobuf",
                        "netty.protocol.protobuf-max-frame-length=6KB")
                .run(context -> {
                    ProtocolDefinition definition = context.getBean("protobufProtocolDefinition", ProtocolDefinition.class);
                    NioSocketChannel channel = configure(definition);
                    try {
                        assertThat(channel.pipeline().names())
                                .containsSubsequence("protobufFrameDecoder", "protobufDecoder",
                                        "protobufTraceIdExtractor", "protobufToMessageConverter");
                        ProtobufMagicFrameDecoder decoder =
                                (ProtobufMagicFrameDecoder) channel.pipeline().get("protobufFrameDecoder");
                        assertThat(intField(decoder, "maxFrameLength")).isEqualTo(6144);
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    @Test
    void shouldApplyConfiguredHttpMaxContentLength() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol.name=http",
                        "netty.protocol.http-max-content-length=2KB")
                .run(context -> {
                    ProtocolDefinition definition = context.getBean("httpProtocolDefinition", ProtocolDefinition.class);
                    NioSocketChannel channel = configure(definition);
                    try {
                        HttpObjectAggregator aggregator =
                                (HttpObjectAggregator) channel.pipeline().get("httpAggregator");
                        assertThat(intField(aggregator, "maxContentLength")).isEqualTo(2048);
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    @Test
    void shouldApplyConfiguredBinaryMaxFrameLength() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol.name=binary",
                        "netty.protocol.binary-max-frame-length=5KB")
                .run(context -> {
                    ProtocolDefinition definition = context.getBean("binaryProtocolDefinition", ProtocolDefinition.class);
                    NioSocketChannel channel = configure(definition);
                    try {
                        RawBinaryDecoder decoder = (RawBinaryDecoder) channel.pipeline().get("rawBinaryDecoder");
                        assertThat(intField(decoder, "maxFrameLength")).isEqualTo(5120);
                    } finally {
                        channel.unsafe().closeForcibly();
                    }
                });
    }

    private NioSocketChannel configure(ProtocolDefinition definition) {
        NioSocketChannel channel = new NioSocketChannel();
        definition.configure(channel, runtimeContext());
        return channel;
    }

    private ProtocolRuntimeContext runtimeContext() {
        return new ProtocolRuntimeContext(
                null,
                new MessageDispatchPreparationHandler(),
                new MessageDispatcherHandler(Mockito.mock(MessageDispatchService.class)),
                new GlobalExceptionHandler(new ProtocolDefinitionRegistry()),
                new OutboundLoggingHandler(new NettyProperties()),
                new OutboundExceptionHandler(),
                Mockito.mock(OutboundWriteMetricsHandler.class),
                null,
                new ProtocolMessageMapperRegistry());
    }

    private int intField(Object target, String name) {
        Field field = findField(target.getClass(), name);
        try {
            field.setAccessible(true);
            return field.getInt(target);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("读取字段失败: " + name, ex);
        }
    }

    private Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ex) {
                current = current.getSuperclass();
            }
        }
        throw new IllegalStateException("未找到字段: " + name);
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
