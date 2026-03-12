package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.protocol.ProtocolDetectionRegistry;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.core.protocol.ProtocolPipelineConfigurator;
import org.dw.netty.core.protocol.support.ProtobufMessageMapper;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;

/**
 * starter 聚合入口接入模式测试。
 * <p>
 * 直接针对 `NettyAutoConfiguration` 验证最小 / 标准 / 扩展三类接入模式，
 * 确保业务工程无需额外组件扫描即可拿到框架基础设施 Bean。
 */
class NettyAutoConfigurationStarterModeTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
            .withUserConfiguration(TestInfrastructureConfiguration.class)
            .withPropertyValues(
                    "netty.server.port=0",
                    "netty.logging.enabled=false");

    @Test
    void shouldLoadMinimalStarterModeWithoutAdditionalScanning() {
        contextRunner
                .withUserConfiguration(MinimalModeConfiguration.class)
                .withPropertyValues(
                        "netty.selector.enabled=false",
                        "netty.protocol=string-v1",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(NettyMessageService.class);
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context).hasSingleBean(MessageDispatchService.class);
                    assertThat(context).hasSingleBean(MessageDispatcherHandler.class);
                    assertThat(context).hasSingleBean(ProtocolConfiguratorRegistry.class);
                    assertThat(context).hasSingleBean(org.dw.netty.core.protocol.ProtocolConfiguratorFactory.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context).doesNotHaveBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context).doesNotHaveBean("nettyServerHealthIndicator");
                    assertThat(context).doesNotHaveBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(MinimalModeProcessor.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("string-v1");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadStandardStarterModeWithMetricsAndHealthIndicators() {
        contextRunner
                .withUserConfiguration(StandardModeConfiguration.class)
                .withPropertyValues(
                        "netty.selector.enabled=false",
                        "netty.protocol=json-v1",
                        "netty.metrics.enabled=true",
                        "netty.health-check-enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(DuplexMetricsHandler.class);
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context).hasSingleBean(ProtocolConfiguratorRegistry.class);
                    assertThat(context).doesNotHaveBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(StandardModeProcessor.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("json-v1");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadExtendedStarterModeWithProtocolDetectionAndExtensions() {
        contextRunner
                .withUserConfiguration(ExtendedModeConfiguration.class)
                .withPropertyValues(
                        "netty.selector.enabled=true",
                        "netty.protocol=protobuf",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=true",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolDetectionRegistry.class);
                    assertThat(context).hasSingleBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context).hasSingleBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context).hasSingleBean(ProtobufToMessageConverter.class);
                    assertThat(context).hasSingleBean(OutboundMessageInterceptorHandler.class);
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(ProtocolDetectionRegistry.class).size()).isGreaterThanOrEqualTo(5);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .contains("binary", "custom-test", "http", "json-v1", "protobuf", "string-v1");
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(ExtendedModeProcessor.class);

                    Message mappedMessage = context.getBean(ProtobufMessageMapperRegistry.class)
                            .performExactlyOnce("test-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                    assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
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

    @Configuration(proxyBeanMethods = false)
    static class MinimalModeConfiguration {

        @Bean
        MinimalModeProcessor minimalModeProcessor() {
            return new MinimalModeProcessor();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class StandardModeConfiguration {

        @Bean
        StandardModeProcessor standardModeProcessor() {
            return new StandardModeProcessor();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExtendedModeConfiguration {

        @Bean
        ExtendedModeProcessor extendedModeProcessor() {
            return new ExtendedModeProcessor();
        }

        @Bean
        TestOutboundInterceptor testOutboundInterceptor() {
            return new TestOutboundInterceptor();
        }

        @Bean
        ProtocolPipelineConfigurator customProtocolConfigurator() {
            return new ProtocolPipelineConfigurator() {
                @Override
                public String getProtocolName() {
                    return "custom-test";
                }

                @Override
                public ProtocolMessageExchangePattern getMessageExchangePattern() {
                    return ProtocolMessageExchangePattern.BUSINESS_MESSAGE;
                }

                @Override
                public void configure(SocketChannel ch) {
                }
            };
        }

        @Bean
        ProtobufMessageMapper<MessageProto.Heartbeat, TestMappedMessage> testHeartbeatMapper() {
            return new ProtobufMessageMapper<>() {
                @Override
                public TestMappedMessage map(MessageProto.Heartbeat protobuf) {
                    return new TestMappedMessage();
                }

                @Override
                public boolean match(MessageProto.Heartbeat message) {
                    return true;
                }

                @Override
                public String mark() {
                    return "test-heartbeat";
                }

                @Override
                public int getOrder() {
                    return 0;
                }
            };
        }
    }

    /**
     * 测试入站消息。
     */
    static class TestInboundMessage extends AbstractMessage {
    }

    /**
     * 测试映射后的业务消息。
     */
    static class TestMappedMessage extends AbstractMessage {
    }

    /**
     * 最小接入模式处理器。
     */
    static class MinimalModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    /**
     * 标准接入模式处理器。
     */
    static class StandardModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    /**
     * 扩展接入模式处理器。
     */
    static class ExtendedModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    /**
     * 测试出站消息拦截器。
     */
    static class TestOutboundInterceptor implements OutboundMessageInterceptor<TestMappedMessage> {
        @Override
        public Class<TestMappedMessage> getMessageType() {
            return TestMappedMessage.class;
        }

        @Override
        public boolean preProcess(ChannelHandlerContext ctx, TestMappedMessage message) {
            return true;
        }

        @Override
        public void postProcess(ChannelHandlerContext ctx, TestMappedMessage message, boolean success) {
        }
    }
}
