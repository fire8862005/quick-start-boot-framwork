package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistrar;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.core.protocol.ProtocolConfiguratorFactory;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistrar;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.core.protocol.ProtocolPipelineConfigurator;
import org.dw.netty.core.protocol.support.ProtobufMessageMapper;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;

/**
 * 接入模式与扩展点测试。
 * <p>
 * 使用模式化上下文测试固化“最小接入 / 标准接入 / 扩展接入”三类 Bean 组合，
 * 同时验证消息处理器、协议配置器、出站拦截器、Protobuf 映射器等扩展点可被自动发现。
 */
class NettyAccessModeExtensionPointTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestInfrastructureConfiguration.class)
            .withPropertyValues(
                    "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false",
                    "netty.logging.enabled=false");

    @Test
    void shouldLoadMinimalAccessModeWithSingleMessageProcessor() {
        contextRunner
                .withUserConfiguration(MinimalModeConfiguration.class)
                .withPropertyValues(
                        "netty.selector.enabled=false",
                        "netty.protocol=string-v1")
                .run(context -> {
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context).hasSingleBean(MessageProcessorRegistrar.class);
                    assertThat(context).hasSingleBean(MessageDispatchService.class);
                    assertThat(context).hasSingleBean(MessageDispatcherHandler.class);
                    assertThat(context).doesNotHaveBean(OutboundMessageInterceptorHandler.class);
                    assertThat(context).doesNotHaveBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(MinimalModeProcessor.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .containsExactly("string-v1");
                });
    }

    @Test
    void shouldLoadStandardAccessModeWithDistributedConnectionAndOutboundInterceptor() {
        contextRunner
                .withUserConfiguration(StandardModeConfiguration.class)
                .withBean(TestOutboundInterceptor.class, TestOutboundInterceptor::new)
                .withPropertyValues(
                        "netty.selector.enabled=false",
                        "netty.protocol=string-v1",
                        "netty.connection.mode=DISTRIBUTED",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(OutboundMessageInterceptorHandler.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(StandardModeProcessor.class);
                });
    }

    @Test
    void shouldLoadExtendedAccessModeAndDiscoverCustomExtensionPoints() {
        contextRunner
                .withUserConfiguration(ExtendedModeConfiguration.class)
                .withBean(TestOutboundInterceptor.class, TestOutboundInterceptor::new)
                .withPropertyValues(
                        "netty.selector.enabled=true",
                        "netty.protocol=protobuf",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolDetectionHandlerFactory.class);
                    assertThat(context).hasSingleBean(ProtobufMessageMapperRegistry.class);
                    assertThat(context).hasSingleBean(OutboundMessageInterceptorHandler.class);
                    assertThat(context.getBean(ProtocolConfiguratorRegistry.class).getAvailableProtocols())
                            .contains("custom-test", "protobuf", "string-v1", "json-v1", "http", "binary");
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(ExtendedModeProcessor.class);

                    Message mappedMessage = context.getBean(ProtobufMessageMapperRegistry.class)
                            .performExactlyOnce("test-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                    assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({
            NettyCodecConfiguration.class,
            NettyHandlerConfiguration.class,
            NettyOutboundHandlerConfiguration.class,
            ProtocolDetectionConfiguration.class,
            ProtocolConfiguratorConfiguration.class,
            ProtocolConfiguratorFactory.class,
            ProtocolConfiguratorRegistrar.class,
            ProtocolConfiguratorRegistry.class,
            ProtobufToMessageConverter.class
    })
    static class TestInfrastructureConfiguration {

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
        MessageProcessorRegistry messageProcessorRegistry() {
            return new MessageProcessorRegistry();
        }

        @Bean
        MessageProcessorRegistrar messageProcessorRegistrar(MessageProcessorRegistry messageProcessorRegistry) {
            return new MessageProcessorRegistrar(messageProcessorRegistry);
        }

        @Bean
        MessageDispatchService messageDispatchService(MessageProcessorRegistry messageProcessorRegistry) {
            return new MessageDispatchService(messageProcessorRegistry);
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
            Mockito.when(strategy.getOrder()).thenReturn(0);
            return strategy;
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
