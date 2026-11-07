package org.dw.netty.core.handle.out;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.StringMessage;
import org.dw.netty.api.outbound.OutboundMessageInterceptor;
import org.dw.netty.core.message.SendResultPromise;
import org.junit.jupiter.api.Test;

import io.netty.channel.embedded.EmbeddedChannel;

class OutboundMessageInterceptorHandlerTest {

    @Test
    void shouldMatchInterceptorByRuntimeTypeWhenMessageTypeIsNotProvided() {
        AtomicReference<SendResult> observedResult = new AtomicReference<>();
        OutboundMessageInterceptor<DirectMessage> interceptor = new OutboundMessageInterceptor<>() {
            @Override
            public Class<DirectMessage> getMessageType() {
                return DirectMessage.class;
            }

            @Override
            public boolean beforeSend(MessageContext context, DirectMessage message) {
                return false;
            }

            @Override
            public void afterSend(MessageContext context, DirectMessage message, SendResult result) {
                observedResult.set(result);
            }
        };
        EmbeddedChannel channel = new EmbeddedChannel(new OutboundMessageInterceptorHandler(List.of(interceptor)));
        channel.attr(ChannelAttributes.CONNECTION_ID).set("conn-1");
        SendResultPromise promise = new SendResultPromise(channel);

        channel.writeAndFlush(new DirectMessage(), promise);

        SendResult result = observedResult.get();
        assertThat(promise.isSuccess()).isTrue();
        assertThat(promise.rejected()).isTrue();
        assertThat((Object) result).isNotNull();
        assertThat(result.status()).isEqualTo(SendStatus.REJECTED);
        assertThat((Object) channel.readOutbound()).isNull();
        channel.finishAndReleaseAll();
    }

    private static final class DirectMessage implements Message {

        @Override
        public String getTraceId() {
            return null;
        }

        @Override
        public String getId() {
            return "direct-1";
        }

        @Override
        public long getTimestamp() {
            return 0;
        }

    }

    @Test
    void shouldExposeRejectedResultWithoutWritingMessage() {
        AtomicReference<SendResult> observedResult = new AtomicReference<>();
        OutboundMessageInterceptor<StringMessage> interceptor = new OutboundMessageInterceptor<>() {
            @Override
            public Class<StringMessage> getMessageType() {
                return StringMessage.class;
            }

            @Override
            public boolean beforeSend(MessageContext context, StringMessage message) {
                return false;
            }

            @Override
            public void afterSend(MessageContext context, StringMessage message, SendResult result) {
                observedResult.set(result);
            }
        };
        EmbeddedChannel channel = new EmbeddedChannel(new OutboundMessageInterceptorHandler(List.of(interceptor)));
        channel.attr(ChannelAttributes.CONNECTION_ID).set("conn-1");
        SendResultPromise promise = new SendResultPromise(channel);

        channel.writeAndFlush(new StringMessage("blocked"), promise);
        Object outbound = channel.readOutbound();

        assertThat(promise.isSuccess()).isTrue();
        assertThat(promise.rejected()).isTrue();
        assertThat(observedResult.get().status()).isEqualTo(SendStatus.REJECTED);
        assertThat(outbound).isNull();
        channel.finishAndReleaseAll();
    }

}
