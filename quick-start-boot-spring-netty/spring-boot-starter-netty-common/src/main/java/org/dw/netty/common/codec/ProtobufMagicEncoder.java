package org.dw.netty.common.codec;

import com.google.protobuf.Message;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * 将 Protobuf Message 编码为带魔数和长度域的二进制帧。
 * <p>
 * 帧格式：
 * +--------+--------+------------------+
 * | Magic  | Length | Protobuf Payload |
 * | (2B)   | (4B)   | (N bytes)        |
 * +--------+--------+------------------+
 * <p>
 * Magic: 0xCAFE (大端)
 * Length: payload.length (大端，4字节)
 */
@ChannelHandler.Sharable
public class ProtobufMagicEncoder extends MessageToByteEncoder<Message> {

    // ✅ 改为 'P' (0x50) 和 'B' (0x42)
    private static final byte MAGIC_0 = 0x50; // 'P'
    private static final byte MAGIC_1 = 0x42; // 'B'

    @Override
    protected void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        byte[] payload = msg.toByteArray();
        int length = payload.length;

        // 写入魔数 "PB"
        out.writeByte(MAGIC_0);
        out.writeByte(MAGIC_1);

        // 写入长度（4字节，大端）
        out.writeInt(length);

        // 写入 Protobuf 数据
        out.writeBytes(payload);
    }
}