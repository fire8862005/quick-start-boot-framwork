package org.dw.netty.common.codec;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

class ProtobufMagicFrameDecoderTest {

    @Test
    void shouldDecodeValidProtobufFrame() throws Exception {
        byte[] rawPayload = new byte[] {0x11, 0x22, 0x33};
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufMagicFrameDecoder(1024));

        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(frame(rawPayload)))).isTrue();

        ByteBuf payload = channel.readInbound();
        try {
            assertThat(toBytes(payload)).containsExactly(rawPayload);
        } finally {
            payload.release();
            channel.finishAndReleaseAll();
        }
    }

    @Test
    void shouldCloseChannelWhenMagicHeaderIsInvalid() {
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufMagicFrameDecoder());

        channel.writeInbound(Unpooled.wrappedBuffer(new byte[] {
                0x01, 0x02, 0, 0, 0, 1, 0x11
        }));

        assertThat(channel.isActive()).isFalse();
        assertThat((Object) channel.readInbound()).isNull();
        channel.finishAndReleaseAll();
    }

    @Test
    void shouldCloseChannelWhenLengthIsNegative() {
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufMagicFrameDecoder());

        channel.writeInbound(Unpooled.wrappedBuffer(new byte[] {
                0x50, 0x42, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF
        }));

        assertThat(channel.isActive()).isFalse();
        assertThat((Object) channel.readInbound()).isNull();
        channel.finishAndReleaseAll();
    }

    @Test
    void shouldCloseChannelWhenFrameLengthExceedsConfiguredLimit() {
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufMagicFrameDecoder(4));

        channel.writeInbound(Unpooled.wrappedBuffer(frame(new byte[] {0x01, 0x02, 0x03, 0x04, 0x05})));

        assertThat(channel.isActive()).isFalse();
        assertThat((Object) channel.readInbound()).isNull();
        channel.finishAndReleaseAll();
    }

    @Test
    void shouldWaitForMoreBytesWhenFrameIsIncomplete() {
        byte[] frame = frame(new byte[] {0x01, 0x02, 0x03});
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufMagicFrameDecoder());

        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(frame, 0, frame.length - 1))).isFalse();
        assertThat((Object) channel.readInbound()).isNull();
        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(frame, frame.length - 1, 1))).isTrue();

        ByteBuf payload = channel.readInbound();
        try {
            assertThat(toBytes(payload)).containsExactly(0x01, 0x02, 0x03);
        } finally {
            payload.release();
            channel.finishAndReleaseAll();
        }
    }

    private byte[] frame(byte[] payload) {
        ByteBuf buffer = Unpooled.buffer(6 + payload.length);
        buffer.writeByte(0x50);
        buffer.writeByte(0x42);
        buffer.writeInt(payload.length);
        buffer.writeBytes(payload);
        byte[] frame = new byte[buffer.readableBytes()];
        buffer.readBytes(frame);
        buffer.release();
        return frame;
    }

    private byte[] toBytes(ByteBuf payload) {
        byte[] bytes = new byte[payload.readableBytes()];
        payload.readBytes(bytes);
        return bytes;
    }
}
