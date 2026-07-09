package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.message.AbstractMessage;
import org.dw.netty.api.message.Message;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.Attribute;

class InboundMessageInterceptionServiceTest {

    @Test
    void shouldApplyInterceptorsInOrderAndAllowMessageReplacement() throws Exception {
        InboundMessageInterceptorRegistry registry = new InboundMessageInterceptorRegistry();
        List<String> invocations = new ArrayList<>();
        registry.register(new TestInterceptor(
                "globalAudit",
                Message.class,
                0,
                InboundInterceptorFailurePolicy.BLOCK,
                invocations,
                message -> new ReplacedMessage(((OriginalMessage) message).getValue() + "-replaced")));
        registry.register(new TestInterceptor(
                "replacedEnricher",
                ReplacedMessage.class,
                10,
                InboundInterceptorFailurePolicy.BLOCK,
                invocations,
                message -> {
                    ReplacedMessage replacedMessage = (ReplacedMessage) message;
                    replacedMessage.setValue(replacedMessage.getValue() + "-enriched");
                    return replacedMessage;
                }));

        InboundMessageInterceptionService service = new InboundMessageInterceptionService(registry);

        Message intercepted = service.intercept(mockContext(), new OriginalMessage("payload"));

        assertThat(intercepted).isInstanceOf(ReplacedMessage.class);
        assertThat(((ReplacedMessage) intercepted).getValue()).isEqualTo("payload-replaced-enriched");
        assertThat(invocations).containsExactly("globalAudit", "replacedEnricher");
    }

    @Test
    void shouldContinueWhenInterceptorFailsWithContinuePolicy() throws Exception {
        InboundMessageInterceptorRegistry registry = new InboundMessageInterceptorRegistry();
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        List<String> invocations = new ArrayList<>();
        registry.register(new TestInterceptor(
                "continueFirst",
                OriginalMessage.class,
                0,
                InboundInterceptorFailurePolicy.CONTINUE,
                invocations,
                message -> {
                    throw new IllegalStateException("continue failure");
                }));
        registry.register(new TestInterceptor(
                "secondPass",
                OriginalMessage.class,
                10,
                InboundInterceptorFailurePolicy.BLOCK,
                invocations,
                message -> {
                    OriginalMessage originalMessage = (OriginalMessage) message;
                    originalMessage.setValue(originalMessage.getValue() + "-ok");
                    return originalMessage;
                }));

        InboundMessageInterceptionService service = new InboundMessageInterceptionService(
                registry,
                new NettyRuntimeMetricsRecorder(meterRegistry));

        Message intercepted = service.intercept(mockContext(), new OriginalMessage("payload"));

        assertThat(((OriginalMessage) intercepted).getValue()).isEqualTo("payload-ok");
        assertThat(invocations).containsExactly("continueFirst", "secondPass");
        assertThat(meterRegistry.get("netty.inbound.interceptor.failures.total")
                .tag("protocol", ProtocolNames.JSON)
                .tag("interceptor", "continueFirst")
                .tag("messageType", "OriginalMessage")
                .tag("failurePolicy", "CONTINUE")
                .counter()
                .count()).isEqualTo(1.0d);
    }

    @Test
    void shouldBlockWhenInterceptorFailsWithBlockPolicy() {
        InboundMessageInterceptorRegistry registry = new InboundMessageInterceptorRegistry();
        List<String> invocations = new ArrayList<>();
        registry.register(new TestInterceptor(
                "blockingFirst",
                OriginalMessage.class,
                0,
                InboundInterceptorFailurePolicy.BLOCK,
                invocations,
                message -> {
                    throw new IllegalStateException("block failure");
                }));
        registry.register(new TestInterceptor(
                "shouldNotRun",
                OriginalMessage.class,
                10,
                InboundInterceptorFailurePolicy.BLOCK,
                invocations,
                message -> message));

        InboundMessageInterceptionService service = new InboundMessageInterceptionService(registry);

        assertThatThrownBy(() -> service.intercept(mockContext(), new OriginalMessage("payload")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("block failure");
        assertThat(invocations).containsExactly("blockingFirst");
    }

    private ChannelHandlerContext mockContext() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        @SuppressWarnings("unchecked")
        Attribute<String> protocolAttribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        when(channel.attr(ChannelAttributes.PROTOCOL_TYPE)).thenReturn(protocolAttribute);
        when(protocolAttribute.get()).thenReturn(ProtocolNames.JSON);
        return ctx;
    }

    private static final class OriginalMessage extends AbstractMessage {

        private String value;

        private OriginalMessage(String value) {
            this.value = value;
        }

        private String getValue() {
            return value;
        }

        private void setValue(String value) {
            this.value = value;
        }
    }

    private static final class ReplacedMessage extends AbstractMessage {

        private String value;

        private ReplacedMessage(String value) {
            this.value = value;
        }

        private String getValue() {
            return value;
        }

        private void setValue(String value) {
            this.value = value;
        }
    }

    @FunctionalInterface
    private interface InterceptFunction {
        Message apply(Message message) throws Exception;
    }

    private static final class TestInterceptor implements InboundMessageInterceptorDelegate {

        private final String name;
        private final Class<? extends Message> messageType;
        private final int order;
        private final InboundInterceptorFailurePolicy failurePolicy;
        private final List<String> invocations;
        private final InterceptFunction interceptFunction;

        private TestInterceptor(String name,
                                Class<? extends Message> messageType,
                                int order,
                                InboundInterceptorFailurePolicy failurePolicy,
                                List<String> invocations,
                                InterceptFunction interceptFunction) {
            this.name = name;
            this.messageType = messageType;
            this.order = order;
            this.failurePolicy = failurePolicy;
            this.invocations = invocations;
            this.interceptFunction = interceptFunction;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Class<? extends Message> messageType() {
            return messageType;
        }

        @Override
        public boolean supports(ChannelHandlerContext ctx, Message message) {
            return true;
        }

        @Override
        public Message intercept(ChannelHandlerContext ctx, Message message) throws Exception {
            invocations.add(name);
            return interceptFunction.apply(message);
        }

        @Override
        public InboundInterceptorFailurePolicy failurePolicy() {
            return failurePolicy;
        }

        @Override
        public int getOrder() {
            return order;
        }
    }
}
