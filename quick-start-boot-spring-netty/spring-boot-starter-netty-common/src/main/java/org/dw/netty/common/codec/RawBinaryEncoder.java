package org.dw.netty.common.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * 将 byte[] 或 ByteBuf 编码为 Raw Binary 帧：
 * [Magic:2B][Length:4B][Payload:N]
 */
@ChannelHandler.Sharable
public class RawBinaryEncoder extends MessageToByteEncoder<Object> {

    private static final byte MAGIC_0 = (byte) 0xB1;
    private static final byte MAGIC_1 = (byte) 0xB2;

    @Override
    protected void encode(ChannelHandlerContext ctx, Object msg, ByteBuf out) throws Exception {
        byte[] payload;

        if (msg instanceof byte[]) {
            payload = (byte[]) msg;
        } else if (msg instanceof ByteBuf) {
            ByteBuf buf = (ByteBuf) msg;
            payload = new byte[buf.readableBytes()];
            buf.readBytes(payload);
        } else {
            throw new IllegalArgumentException("RawBinaryEncoder only supports byte[] or ByteBuf, got: " + msg.getClass());
        }

        out.writeByte(MAGIC_0);
        out.writeByte(MAGIC_1);
        out.writeInt(payload.length);      // 大端
        out.writeBytes(payload);
    }
}