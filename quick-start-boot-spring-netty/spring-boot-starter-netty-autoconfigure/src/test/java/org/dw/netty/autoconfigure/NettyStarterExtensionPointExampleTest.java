package org.dw.netty.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.core.protocol.support.ProtobufMessageMapper;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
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

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.concurrent.EventExecutorGroup;

/**
 * starter 扩展点最小示例测试。
 * <p>
 * 通过最小可运行示例固化消息处理器、Protobuf 映射器、出站拦截器以及
 * 运维监控扩展点在 starter 聚合入口下的真实装配方式。
 */
class NettyStarterExtensionPointExampleTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, NettyAutoConfiguration.class))
            .withUserConfiguration(TestInfrastructureConfiguration.class)
            .withPropertyValues(
                    "netty.server.port=0",
                    "netty.selector.enabled=false",
                    "netty.logging.enabled=false");

    @Test
    void shouldRegisterCustomMessageProcessorExample() {
        contextRunner
                .withUserConfiguration(MessageProcessorExtensionConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=string-v1",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(MessageProcessorRegistry.class);
                    assertThat(context.getBean(MessageProcessorRegistry.class).size()).isEqualTo(1);
                    assertThat(context.getBean(MessageProcessorRegistry.class).getProcessor(TestInboundMessage.class))
                            .isInstanceOf(CustomMessageProcessor.class);
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldRegisterCustomProtobufMapperExample() {
        contextRunner
                .withUserConfiguration(ProtobufMapperExtensionConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=protobuf",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProtobufMessageMapperRegistry.class);
                    Message mappedMessage = context.getBean(ProtobufMessageMapperRegistry.class)
                            .performExactlyOnce("example-heartbeat", MessageProto.Heartbeat.getDefaultInstance());
                    assertThat(mappedMessage).isInstanceOf(TestMappedMessage.class);
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldRegisterCustomOutboundInterceptorExample() {
        contextRunner
                .withUserConfiguration(OutboundInterceptorExtensionConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=string-v1",
                        "netty.metrics.enabled=false",
                        "netty.health-check-enabled=false",
                        "netty.outbound.interceptor.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(CustomOutboundInterceptor.class);
                    assertThat(context).hasSingleBean(OutboundMessageInterceptorHandler.class);
                    verify(context.getBean(NettyServer.class)).start();
                });
    }

    @Test
    void shouldRegisterOpsExtensionExamples() {
        contextRunner
                .withUserConfiguration(OpsExtensionConfiguration.class)
                .withPropertyValues(
                        "netty.protocol=string-v1",
                        "netty.metrics.enabled=true",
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
            return Mockito.mock(NettyServer.class);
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
        ProtobufMessageMapper<MessageProto.Heartbeat, TestMappedMessage> exampleHeartbeatMapper() {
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
                    return "example-heartbeat";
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
    static class OpsExtensionConfiguration {

        @Bean(name = "customMeterRegistry")
        MeterRegistry customMeterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean(name = {"nettyServerHealthIndicator", "customServerHealthIndicator"})
        HealthIndicator customServerHealthIndicator() {
            return () -> Health.up().withDetail("source", "starter-example-server").build();
        }

        @Bean(name = {"nettyConnectionHealthIndicator", "customConnectionHealthIndicator"})
        HealthIndicator customConnectionHealthIndicator() {
            return () -> Health.up().withDetail("source", "starter-example-connection").build();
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
     * 测试出站消息。
     */
    static class TestOutboundMessage extends AbstractMessage {
    }

    /**
     * 自定义消息处理器示例。
     */
    static class CustomMessageProcessor extends AbstractCommandProcessor<TestInboundMessage> {
        @Override
        protected void doHandle(ChannelHandlerContext ctx, TestInboundMessage message) {
        }
    }

    /**
     * 自定义出站拦截器示例。
     */
    static class CustomOutboundInterceptor implements OutboundMessageInterceptor<TestOutboundMessage> {
        @Override
        public Class<TestOutboundMessage> getMessageType() {
            return TestOutboundMessage.class;
        }

        @Override
        public boolean preProcess(ChannelHandlerContext ctx, TestOutboundMessage message) {
            return true;
        }

        @Override
        public void postProcess(ChannelHandlerContext ctx, TestOutboundMessage message, boolean success) {
        }
    }
}
