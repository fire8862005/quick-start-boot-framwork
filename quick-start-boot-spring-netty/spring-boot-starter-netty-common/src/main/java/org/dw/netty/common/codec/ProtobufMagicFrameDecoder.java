package org.dw.netty.common.codec;

import java.util.List;

import org.dw.netty.common.support.MdcUtils;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 将带魔数和长度域的 Protobuf 帧解出为 Protobuf 原始载荷。
 * <p>
 * 输入帧格式固定为 `[0x50][0x42][length:4B][payload]`，其中 `0x50 0x42` 对应 ASCII `PB`。
 */
@Slf4j
public class ProtobufMagicFrameDecoder extends ByteToMessageDecoder {

    private static final byte MAGIC_0 = 0x50;

    private static final byte MAGIC_1 = 0x42;

    private static final int HEADER_LENGTH = 6;

    private static final int DEFAULT_MAX_FRAME_LENGTH = 1024 * 1024;

    private final int maxFrameLength;

    public ProtobufMagicFrameDecoder() {
        this(DEFAULT_MAX_FRAME_LENGTH);
    }

    public ProtobufMagicFrameDecoder(int maxFrameLength) {
        if (maxFrameLength <= 0) {
            throw new IllegalArgumentException("maxFrameLength must be greater than 0");
        }
        this.maxFrameLength = maxFrameLength;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (in.readableBytes() < HEADER_LENGTH) {
            return;
        }

        int readerIndex = in.readerIndex();
        if (in.getByte(readerIndex) != MAGIC_0 || in.getByte(readerIndex + 1) != MAGIC_1) {
            // 魔数不匹配说明不是当前统一 Protobuf 帧格式，直接关闭连接避免继续误解码。
            in.skipBytes(in.readableBytes());
            ctx.close();
            return;
        }

        int length = in.getInt(readerIndex + 2);
        if (length < 0 || length > maxFrameLength) {
            ctx.close();
            return;
        }

        if (in.readableBytes() < HEADER_LENGTH + length) {
            return;
        }

        in.skipBytes(HEADER_LENGTH);
        // ProtobufDecoder 需要继续读取 ByteBuf，因此这里保留切片引用并交给后续 pipeline 释放。
        out.add(in.readRetainedSlice(length));
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【解码器异常】: protobuf 帧解码失败: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

}
