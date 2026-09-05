package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.StringMessage;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

class NettyMessageContextTest {

    @Test
    void shouldExposeConnectionMetadataAndSuccessfulReply() {
        ChannelOutboundHandlerAdapter anchor = new ChannelOutboundHandlerAdapter();
        EmbeddedChannel channel = new EmbeddedChannel(anchor);
        channel.attr(ChannelAttributes.CONNECTION_ID).set("conn-1");
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set("string");
        ChannelHandlerContext nettyContext = channel.pipeline().context(anchor);
        NettyMessageContext context = new NettyMessageContext(nettyContext);

        var result = context.reply(new StringMessage("hello")).toCompletableFuture().join();
        Object outbound = channel.readOutbound();

        assertThat(context.connectionId()).isEqualTo("conn-1");
        assertThat(context.protocolName()).isEqualTo("string");
        assertThat(result.status()).isEqualTo(SendStatus.SUCCEEDED);
        assertThat(outbound).isInstanceOf(StringMessage.class);
        channel.finishAndReleaseAll();
    }

    @Test
    void shouldExposeReplyWriteFailure() {
        ChannelOutboundHandlerAdapter failingHandler = new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                promise.setFailure(new IllegalStateException("write failed"));
            }
        };
        ChannelOutboundHandlerAdapter anchor = new ChannelOutboundHandlerAdapter();
        EmbeddedChannel channel = new EmbeddedChannel(failingHandler, anchor);
        channel.attr(ChannelAttributes.CONNECTION_ID).set("conn-1");
        NettyMessageContext context = new NettyMessageContext(channel.pipeline().context(anchor));

        var result = context.reply(new StringMessage("hello")).toCompletableFuture().join();

        assertThat(result.status()).isEqualTo(SendStatus.FAILED);
        assertThat(result.failureMessage()).contains("write failed");
        channel.finishAndReleaseAll();
    }

}
