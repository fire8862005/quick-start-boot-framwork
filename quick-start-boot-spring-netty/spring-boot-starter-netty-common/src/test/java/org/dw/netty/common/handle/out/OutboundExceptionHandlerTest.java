package org.dw.netty.common.handle.out;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.constant.ChannelAttributes;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.Attribute;

class OutboundExceptionHandlerTest {

    @Test
    void shouldPropagateExceptionWhenDownstreamWriteThrows() throws Exception {
        OutboundExceptionHandler handler = new OutboundExceptionHandler();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        ChannelPromise promise = mock(ChannelPromise.class);
        @SuppressWarnings("unchecked")
        Attribute<String> connectionAttribute = mock(Attribute.class);
        IllegalStateException exception = new IllegalStateException("downstream write failed");

        when(ctx.channel()).thenReturn(channel);
        when(channel.attr(ChannelAttributes.CONNECTION_ID)).thenReturn(connectionAttribute);
        when(channel.remoteAddress()).thenReturn(null);
        when(ctx.write("payload", promise)).thenThrow(exception);

        handler.write(ctx, "payload", promise);

        verify(ctx, times(1)).fireExceptionCaught(exception);
    }
}
