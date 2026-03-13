package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.inbound.InboundMessageInterceptor;
import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.InboundMessageInterceptionService;
import org.dw.netty.core.message.InboundMessageInterceptorRegistry;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.support.ProtocolMessageMapper;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.util.concurrent.EventExecutorGroup;

class NettyAutoConfigurationStarterModeTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
            .withUserConfiguration(TestInfrastructureConfiguration.class)
            .withPropertyValues(
                    "netty.server.port=0",
                    "netty.logging.enabled=false");

    @Test
    void shouldStartWithoutBusinessProcessors() {
        contextRunner
                .withPropertyValues(
                        "netty.protocol=string",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(NettyMessageService.class);
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context).hasSingleBean(MessageDispatchService.class);
                    assertThat(context).hasSingleBean(MessageDispatcherHandler.class);
                    assertThat(context).hasSingleBean(InboundMessageInterceptorRegistry.class);
                    assertThat(context).hasSingleBean(InboundMessageInterceptionService.class);
                    assertThat(context).hasSingleBean(ProtocolDefinitionRegistry.class);
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isZero();
                    assertThat(context.getBean(InboundMessageInterceptorRegistry.class).size()).isZero();
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols()).containsExactly("string");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadMinimalStarterModeWithoutAdditionalScanning() {
        contextRunner
                .withUserConfiguration(MinimalModeConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=string",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(NettyMessageService.class);
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context).hasSingleBean(MessageDispatchService.class);
                    assertThat(context).hasSingleBean(MessageDispatcherHandler.class);
                    assertThat(context).hasSingleBean(InboundMessageInterceptorRegistry.class);
                    assertThat(context).hasSingleBean(InboundMessageInterceptionService.class);
                    assertThat(context).hasSingleBean(ProtocolDefinitionRegistry.class);
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size()).isZero();
                    assertThat(context).doesNotHaveBean("nettyServerHealthIndicator");
                    assertThat(context).doesNotHaveBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(MinimalModeProcessor.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("string");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadStandardStarterModeWithMetricsAndHealthIndicators() {
        contextRunner
                .withUserConfiguration(StandardModeConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=json",
                        "netty.metrics.enabled=true",
                        "netty.health-check-enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(DuplexMetricsHandler.class);
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(StandardModeProcessor.class);
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("json");
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadExtendedStarterModeWithCustomProtocolAndExtensions() {
        contextRunner
                .withUserConfiguration(ExtendedCustomModeConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=custom-test",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=true",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolDefinitionRegistry.class);
                    assertThat(context).hasSingleBean(org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler.class);
                    assertThat(context).hasSingleBean(InboundMessageInterceptorRegistry.class);
                    assertThat(context).hasBean("nettyServerHealthIndicator");
                    assertThat(context).hasBean("nettyConnectionHealthIndicator");
                    assertThat(context.getBean(ProtocolDefinitionRegistry.class).getAvailableProtocols())
                            .containsExactly("custom-test");
                    assertThat(context.getBean(InboundMessageInterceptorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(ExtendedModeProcessor.class);
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldLoadExtendedStarterModeWithProtobufMapper() {
        contextRunner
                .withUserConfiguration(ExtendedProtobufModeConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=protobuf",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtocolMessageMapperRegistry.class);
                    assertThat(context.getBean(ProtocolMessageMapperRegistry.class).size("protobuf")).isEqualTo(1);
                    Message mappedMessage = context.getBean(ProtocolMessageMapperRegistry.class)
                            .performExactlyOnce("protobuf", "test-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                    assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestInfrastructureConfiguration {
        @Bean(name = "businessGroup") EventExecutorGroup businessGroup() { return Mockito.mock(EventExecutorGroup.class); }
        @Bean NettyServer nettyServer() { return Mockito.mock(NettyServer.class); }
    }

    @Configuration(proxyBeanMethods = false)
    static class MinimalModeConfiguration {
        @Bean MinimalModeProcessor minimalModeProcessor() { return new MinimalModeProcessor(); }
    }

    @Configuration(proxyBeanMethods = false)
    static class StandardModeConfiguration {
        @Bean StandardModeProcessor standardModeProcessor() { return new StandardModeProcessor(); }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExtendedCustomModeConfiguration {
        @Bean ExtendedModeProcessor extendedModeProcessor() { return new ExtendedModeProcessor(); }
        @Bean TestOutboundInterceptor testOutboundInterceptor() { return new TestOutboundInterceptor(); }
        @Bean TestInboundInterceptor testInboundInterceptor() { return new TestInboundInterceptor(); }
        @Bean(name = "customTestProtocolDefinition")
        ProtocolDefinition customTestProtocolDefinition() {
            return new AbstractProtocolDefinition("custom-test", ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true) {
                @Override protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {}
                @Override protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {}
                @Override public Object buildErrorResponse(ProtocolErrorContext context) { return null; }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExtendedProtobufModeConfiguration {
        @Bean
        ProtocolMessageMapper<MessageProto.Heartbeat, TestMappedMessage> testHeartbeatMapper() {
            return new ProtocolMessageMapper<>() {
                @Override public String protocolName() { return "protobuf"; }
                @Override public String mapperKey() { return "test-heartbeat"; }
                @Override public boolean supports(MessageProto.Heartbeat inbound) { return true; }
                @Override public TestMappedMessage map(MessageProto.Heartbeat inbound) { return new TestMappedMessage(); }
                @Override public int getOrder() { return 0; }
            };
        }
    }

    static class TestInboundMessage extends AbstractMessage {}
    static class TestMappedMessage extends AbstractMessage {}

    static class MinimalModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {}
    }
    static class StandardModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {}
    }
    static class ExtendedModeProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {}
    }
    static class TestOutboundInterceptor implements OutboundMessageInterceptor<TestMappedMessage> {
        @Override public Class<TestMappedMessage> getMessageType() { return TestMappedMessage.class; }
        @Override public boolean preProcess(ChannelHandlerContext ctx, TestMappedMessage message) { return true; }
        @Override public void postProcess(ChannelHandlerContext ctx, TestMappedMessage message, boolean success) {}
    }

    static class TestInboundInterceptor implements InboundMessageInterceptor<TestInboundMessage> {
        @Override public Class<TestInboundMessage> getMessageType() { return TestInboundMessage.class; }
        @Override public TestInboundMessage intercept(ChannelHandlerContext ctx, TestInboundMessage message) { return message; }
        @Override public InboundInterceptorFailurePolicy failurePolicy() { return InboundInterceptorFailurePolicy.BLOCK; }
    }
}
