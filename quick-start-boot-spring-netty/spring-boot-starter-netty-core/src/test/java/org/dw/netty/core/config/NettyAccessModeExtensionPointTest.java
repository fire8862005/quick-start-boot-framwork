package org.dw.netty.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistrar;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistrar;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.support.ProtocolMessageMapper;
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

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.EventExecutorGroup;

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
                .withPropertyValues("netty.protocol=string")
                .run(context -> {
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context).hasSingleBean(MessageProcessorRegistrar.class);
                    assertThat(context).hasSingleBean(MessageDispatchService.class);
                    assertThat(context).hasSingleBean(MessageDispatcherHandler.class);
                    assertThat(context).doesNotHaveBean(org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler.class);
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size()).isZero();
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(MinimalModeProcessor.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("string");
                });
    }

    @Test
    void shouldLoadStandardAccessModeWithDistributedConnectionAndOutboundInterceptor() {
        contextRunner
                .withUserConfiguration(StandardModeConfiguration.class)
                .withBean(TestOutboundInterceptor.class, TestOutboundInterceptor::new)
                .withPropertyValues(
                        "netty.protocol=string",
                        "netty.connection.mode=DISTRIBUTED",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(StandardModeProcessor.class);
                });
    }

    @Test
    void shouldLoadCustomProtocolDefinitionAsExtendedMode() {
        contextRunner
                .withUserConfiguration(ExtendedCustomProtocolConfiguration.class)
                .withBean(TestOutboundInterceptor.class, TestOutboundInterceptor::new)
                .withPropertyValues(
                        "netty.protocol=custom-test",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolDefinitionRegistry.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("custom-test");
                    assertThat(context).hasSingleBean(org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(ExtendedModeProcessor.class);
                });
    }

    @Test
    void shouldLoadProtocolMessageMapperExtension() {
        contextRunner
                .withUserConfiguration(ExtendedProtobufConfiguration.class)
                .withPropertyValues("netty.protocol=protobuf")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size("protobuf")).isEqualTo(1);
                    Message mappedMessage = context.getBean(ProtocolMessageMapperRegistry.class)
                            .performExactlyOnce("protobuf", "test-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                    assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({
            NettyCodecConfiguration.class,
            NettyHandlerConfiguration.class,
            NettyOutboundHandlerConfiguration.class,
            ProtocolDefinitionConfiguration.class
    })
    static class TestInfrastructureConfiguration {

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
    static class ExtendedCustomProtocolConfiguration {
        @Bean
        ExtendedModeProcessor extendedModeProcessor() {
            return new ExtendedModeProcessor();
        }

        @Bean(name = "customTestProtocolDefinition")
        ProtocolDefinition customTestProtocolDefinition() {
            return new AbstractProtocolDefinition("custom-test", ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true) {
                @Override
                protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                }

                @Override
                public Object buildErrorResponse(ProtocolErrorContext context) {
                    return null;
                }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExtendedProtobufConfiguration {
        @Bean
        ProtocolMessageMapper<MessageProto.Heartbeat, TestMappedMessage> testHeartbeatMapper() {
            return new ProtocolMessageMapper<>() {
                @Override
                public String protocolName() {
                    return "protobuf";
                }

                @Override
                public String mapperKey() {
                    return "test-heartbeat";
                }

                @Override
                public boolean supports(MessageProto.Heartbeat inbound) {
                    return true;
                }

                @Override
                public TestMappedMessage map(MessageProto.Heartbeat inbound) {
                    return new TestMappedMessage();
                }

                @Override
                public int getOrder() {
                    return 0;
                }
            };
        }
    }

    static class TestInboundMessage extends AbstractMessage {
    }

    static class TestMappedMessage extends AbstractMessage {
    }

    static class MinimalModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    static class StandardModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    static class ExtendedModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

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
