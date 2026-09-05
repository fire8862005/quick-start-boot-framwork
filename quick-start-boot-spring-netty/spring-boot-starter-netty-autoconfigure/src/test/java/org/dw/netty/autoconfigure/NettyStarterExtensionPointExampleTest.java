package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.inbound.InboundMessageInterceptor;
import org.dw.netty.api.message.AbstractMessage;
import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.message.InboundMessageInterceptorRegistry;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.outbound.OutboundMessageInterceptor;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperResolver;
import org.dw.netty.core.server.NettyServer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.util.concurrent.EventExecutorGroup;

class NettyStarterExtensionPointExampleTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
        .withUserConfiguration(TestInfrastructureConfiguration.class)
        .withPropertyValues("netty.server.port=0");

    @Test
    void shouldRegisterMessageProcessorExtensionExample() {
        contextRunner.withUserConfiguration(MessageProcessorExtensionConfiguration.class)
            .withPropertyValues("netty.protocol.name=string", "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false")
            .run(context -> {
                assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                verify(context.getBean(NettyServer.class)).start();
            });
    }

    @Test
    void shouldRegisterProtobufMapperExtensionExample() {
        contextRunner.withUserConfiguration(ProtobufMapperExtensionConfiguration.class)
            .withPropertyValues("netty.protocol.name=protobuf", "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false")
            .run(context -> {
                assertThat(context).hasSingleBean(ProtocolMessageMapperResolver.class);
                Message mappedMessage = context.getBean(ProtocolMessageMapperResolver.class)
                    .mapExactlyOnce("protobuf", "example-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
                verify(context.getBean(NettyServer.class)).start();
            });
    }

    @Test
    void shouldRegisterOutboundInterceptorExtensionExample() {
        contextRunner.withUserConfiguration(OutboundInterceptorExtensionConfiguration.class)
            .withPropertyValues("netty.protocol.name=string", "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false", "netty.outbound.interceptor.enabled=true")
            .run(context -> {
                assertThat(context).hasSingleBean(CustomOutboundInterceptor.class);
                assertThat(context).hasSingleBean(org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler.class);
                verify(context.getBean(NettyServer.class)).start();
            });
    }

    @Test
    void shouldRegisterInboundInterceptorExtensionExample() {
        contextRunner.withUserConfiguration(InboundInterceptorExtensionConfiguration.class)
            .withPropertyValues("netty.protocol.name=string", "netty.metrics.enabled=false",
                    "netty.health-check-enabled=false")
            .run(context -> {
                assertThat(context).hasSingleBean(InboundMessageInterceptorRegistry.class);
                assertThat(context.getBean(InboundMessageInterceptorRegistry.class).size()).isEqualTo(1);
                assertThat(context).hasSingleBean(CustomInboundInterceptor.class);
                verify(context.getBean(NettyServer.class)).start();
            });
    }

    @Test
    void shouldRegisterOpsExtensionExamples() {
        contextRunner.withUserConfiguration(OpsExtensionConfiguration.class)
            .withPropertyValues("netty.protocol.name=string", "netty.metrics.enabled=true",
                    "netty.health-check-enabled=true")
            .run(context -> {
                assertThat(context).hasSingleBean(MeterRegistry.class);
                assertThat(context).doesNotHaveBean("simpleMeterRegistry");
                assertThat(context.getBean(MeterRegistry.class))
                    .isSameAs(context.getBean("customMeterRegistry", MeterRegistry.class));
                assertThat(context).hasSingleBean(DuplexMetricsHandler.class);
                assertThat(context.getBean("nettyServerHealthIndicator"))
                    .isSameAs(context.getBean("customServerHealthIndicator", HealthIndicator.class));
                assertThat(context.getBean("nettyConnectionHealthIndicator"))
                    .isSameAs(context.getBean("customConnectionHealthIndicator", HealthIndicator.class));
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

    @Configuration(proxyBeanMethods = false)
    static class MessageProcessorExtensionConfiguration {

        @Bean
        CustomMessageProcessor customMessageProcessor() {
            return new CustomMessageProcessor();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class ProtobufMapperExtensionConfiguration {

        @Bean
        ProtocolMessageMapper<MessageProto.Heartbeat, TestMappedMessage> exampleHeartbeatMapper() {
            return new ProtocolMessageMapper<>() {
                @Override
                public String protocolName() {
                    return "protobuf";
                }

                @Override
                public String mapperKey() {
                    return "example-heartbeat";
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

    @Configuration(proxyBeanMethods = false)
    static class OutboundInterceptorExtensionConfiguration {

        @Bean
        CustomOutboundInterceptor customOutboundInterceptor() {
            return new CustomOutboundInterceptor();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class InboundInterceptorExtensionConfiguration {

        @Bean
        CustomInboundInterceptor customInboundInterceptor() {
            return new CustomInboundInterceptor();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class OpsExtensionConfiguration {

        @Bean(name = "customMeterRegistry")
        MeterRegistry customMeterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean(name = { "nettyServerHealthIndicator", "customServerHealthIndicator" })
        HealthIndicator customServerHealthIndicator() {
            return () -> Health.up().withDetail("source", "starter-example-server").build();
        }

        @Bean(name = { "nettyConnectionHealthIndicator", "customConnectionHealthIndicator" })
        HealthIndicator customConnectionHealthIndicator() {
            return () -> Health.up().withDetail("source", "starter-example-connection").build();
        }

    }

    static class TestInboundMessage extends AbstractMessage {

    }

    static class TestMappedMessage extends AbstractMessage {

    }

    static class TestOutboundMessage extends AbstractMessage {

    }

    static class CustomMessageProcessor extends AbstractCommandProcessor<TestInboundMessage> {

        @Override
        protected void doHandle(MessageContext context, TestInboundMessage message) {
        }

    }

    static class CustomOutboundInterceptor implements OutboundMessageInterceptor<TestOutboundMessage> {

        @Override
        public Class<TestOutboundMessage> getMessageType() {
            return TestOutboundMessage.class;
        }

        @Override
        public boolean beforeSend(MessageContext context, TestOutboundMessage message) {
            return true;
        }

        @Override
        public void afterSend(MessageContext context, TestOutboundMessage message, SendResult result) {
        }

    }

    static class CustomInboundInterceptor implements InboundMessageInterceptor<TestInboundMessage> {

        @Override
        public Class<TestInboundMessage> getMessageType() {
            return TestInboundMessage.class;
        }

        @Override
        public TestInboundMessage intercept(MessageContext context, TestInboundMessage message) {
            return message;
        }

        @Override
        public InboundInterceptorFailurePolicy failurePolicy() {
            return InboundInterceptorFailurePolicy.BLOCK;
        }

    }

}
