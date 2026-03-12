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
import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.protocol.ProtocolConfiguratorFactory;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistrar;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import io.netty.handler.codec.json.JsonObjectDecoder;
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
    void shouldLoadStringBeansByDefaultWhenSelectorDisabled() {
        contextRunner.run(context -> {
            assertThat(context).hasBean("stringProtocolConfigurator");
            assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
            assertThat(context).doesNotHaveBean("jsonProtocolConfigurator");
            assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
            assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
            assertThat(context).hasSingleBean(StringToMessageDecoder.class);
            assertThat(context).hasSingleBean(MessageToStringEncoder.class);
            assertThat(context).hasSingleBean(StringTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(StringDecoder.class);
            assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
            assertThat(context).doesNotHaveBean(MessageToJsonEncoder.class);
            assertThat(context).doesNotHaveBean(JsonTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(HttpServerHandler.class);
            assertThat(context).doesNotHaveBean(HttpTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(ProtobufTraceIdExtractor.class);
            assertThat(context).doesNotHaveBean(ProtobufMessageMapperRegistry.class);
            assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
            assertThat(context).doesNotHaveBean(JsonObjectDecoder.class);
            assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                    .containsExactly("string-v1");
        });
    }

    @Test
    void shouldLoadOnlyJsonBeansForJsonProtocol() {
        contextRunner
                .withPropertyValues(
                        "netty.selector.enabled=false",
                        "netty.protocol=json-v1")
                .run(context -> {
                    assertThat(context).hasBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
                    assertThat(context).hasSingleBean(StringDecoder.class);
                    assertThat(context).hasSingleBean(JsonToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToJsonEncoder.class);
                    assertThat(context).hasSingleBean(JsonTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(MessageToStringEncoder.class);
                    assertThat(context).doesNotHaveBean(StringTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("json-v1");
                });
    }

    @Test
    void shouldLoadAllProtocolBeansWhenSelectorEnabled() {
        contextRunner
                .withPropertyValues("netty.selector.enabled=true")
                .run(context -> {
                    assertThat(context).hasBean("httpProtocolConfigurator");
                    assertThat(context).hasBean("stringProtocolConfigurator");
                    assertThat(context).hasBean("jsonProtocolConfigurator");
                    assertThat(context).hasBean("protobufProtocolConfigurator");
                    assertThat(context).hasBean("rawBinaryProtocolConfigurator");
                    assertThat(context).hasSingleBean(HttpServerHandler.class);
                    assertThat(context).hasSingleBean(HttpTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(StringToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToStringEncoder.class);
                    assertThat(context).hasSingleBean(StringTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(StringDecoder.class);
                    assertThat(context).hasSingleBean(JsonToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToJsonEncoder.class);
                    assertThat(context).hasSingleBean(JsonTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(ProtobufTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context).hasSingleBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(JsonObjectDecoder.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("binary", "http", "json-v1", "protobuf", "string-v1");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({
            NettyCodecConfiguration.class,
            NettyHandlerConfiguration.class,
            NettyOutboundHandlerConfiguration.class,
            ProtocolConfiguratorConfiguration.class,
            ProtocolConfiguratorFactory.class,
            ProtocolConfiguratorRegistrar.class,
            ProtocolConfiguratorRegistry.class,
            ProtobufToMessageConverter.class
    })
    static class TestConfiguration {

        @Bean
        NettyProperties nettyProperties() {
            return new NettyProperties();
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
        CompositeProtocolDetectionStrategy compositeProtocolDetectionStrategy() {
            CompositeProtocolDetectionStrategy strategy = Mockito.mock(CompositeProtocolDetectionStrategy.class);
            Mockito.when(strategy.getName()).thenReturn("test-composite");
            return strategy;
        }
    }
}
