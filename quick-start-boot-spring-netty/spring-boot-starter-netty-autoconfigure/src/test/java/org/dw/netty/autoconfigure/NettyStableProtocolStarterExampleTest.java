package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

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
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.util.concurrent.EventExecutorGroup;

/**
 * 正式支持协议的 starter 最小示例测试。
 * <p>
 * 通过可执行测试固化 `string-v1`、`json-v1`、`protobuf`、`binary`、`http`
 * 五种正式支持协议的最小接入基线，避免后续重构破坏示例可用性。
 */
class NettyStableProtocolStarterExampleTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
            .withUserConfiguration(TestInfrastructureConfiguration.class)
            .withPropertyValues(
                    "netty.server.port=0",
                    "netty.selector.enabled=false",
                    "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false",
                    "netty.logging.enabled=false");

    @Test
    void shouldStartMinimalStringProtocolExample() {
        contextRunner
                .withPropertyValues("netty.protocol=string-v1")
                .run(context -> {
                    assertThat(context).hasBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
                    assertThat(context).hasSingleBean(StringToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToStringEncoder.class);
                    assertThat(context).hasSingleBean(StringTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("string-v1");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldStartMinimalJsonProtocolExample() {
        contextRunner
                .withPropertyValues("netty.protocol=json-v1")
                .run(context -> {
                    assertThat(context).hasBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
                    assertThat(context).hasSingleBean(JsonToMessageDecoder.class);
                    assertThat(context).hasSingleBean(MessageToJsonEncoder.class);
                    assertThat(context).hasSingleBean(JsonTraceIdExtractor.class);
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("json-v1");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldStartMinimalProtobufProtocolExample() {
        contextRunner
                .withPropertyValues("netty.protocol=protobuf")
                .run(context -> {
                    assertThat(context).hasBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
                    assertThat(context).hasSingleBean(ProtobufTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context).hasSingleBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("protobuf");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldStartMinimalBinaryProtocolExample() {
        contextRunner
                .withPropertyValues("netty.protocol=binary")
                .run(context -> {
                    assertThat(context).hasBean("rawBinaryProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("httpProtocolConfigurator");
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(HttpServerHandler.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("binary");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldStartMinimalHttpProtocolExample() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol=http",
                        "netty.health-check-enabled=true")
                .run(context -> {
                    assertThat(context).hasBean("httpProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("stringProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("jsonProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("protobufProtocolConfigurator");
                    assertThat(context).doesNotHaveBean("rawBinaryProtocolConfigurator");
                    assertThat(context).hasSingleBean(HttpServerHandler.class);
                    assertThat(context).hasSingleBean(HttpTraceIdExtractor.class);
                    assertThat(context).hasSingleBean(HealthCheckHandler.class);
                    assertThat(context).doesNotHaveBean(StringToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(JsonToMessageDecoder.class);
                    assertThat(context).doesNotHaveBean(ProtobufToMessageConverter.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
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
            return Mockito.mock(NettyServer.class);
        }
    }
}
