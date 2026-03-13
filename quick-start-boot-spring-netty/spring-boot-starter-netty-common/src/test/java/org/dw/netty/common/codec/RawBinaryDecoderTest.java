package org.dw.netty.common.codec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

class RawBinaryDecoderTest {

    @Test
    void shouldCloseChannelWhenMagicHeaderIsInvalid() {
        EmbeddedChannel channel = new EmbeddedChannel(new RawBinaryDecoder());

        channel.writeInbound(Unpooled.wrappedBuffer(new byte[] {
                (byte) 0x01, (byte) 0x02, 0, 0, 0, 1, 0x11
        }));

        assertThat(channel.isActive()).isFalse();
        channel.finishAndReleaseAll();
    }
}
