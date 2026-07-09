package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.netty.api.message.AbstractMessage;
import org.dw.netty.api.processor.MessageProcessor;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelHandlerContext;

class MessageProcessorRegistryTest {

    @Test
    void shouldRegisterAndResolveProcessor() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        TestProcessor processor = new TestProcessor();

        registry.register(processor);

        assertThat(registry.getProcessor(TestMessage.class)).isSameAs(processor);
    }

    @Test
    void shouldFailFastWhenProcessorTypeConflicts() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();

        registry.register(new TestProcessor());

        assertThatThrownBy(() -> registry.register(new DuplicateTestProcessor()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TestMessage.class.getName());
    }

    private static final class TestMessage extends AbstractMessage {
    }

    private static final class TestProcessor implements MessageProcessor<TestMessage> {

        @Override
        public void handle(ChannelHandlerContext ctx, TestMessage message) {
        }

        @Override
        public Class<TestMessage> getMessageType() {
            return TestMessage.class;
        }
    }

    private static final class DuplicateTestProcessor implements MessageProcessor<TestMessage> {

        @Override
        public void handle(ChannelHandlerContext ctx, TestMessage message) {
        }

        @Override
        public Class<TestMessage> getMessageType() {
            return TestMessage.class;
        }
    }
}
