package org.dw.netty.common.codec;

import java.util.List;

import org.dw.netty.common.support.MdcUtils;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 将 Raw Binary 帧解码为 byte[] 输入帧格式: [Magic:2B][Length:4B][Payload:N] 输出: byte[]
 */
@Slf4j
public class RawBinaryDecoder extends ByteToMessageDecoder {

    private static final byte MAGIC_0 = (byte) 0xB1;

    private static final byte MAGIC_1 = (byte) 0xB2;

    private static final int DEFAULT_MAX_FRAME_LENGTH = 1024 * 1024;

    private final int maxFrameLength;

    public RawBinaryDecoder() {
        this(DEFAULT_MAX_FRAME_LENGTH);
    }

    public RawBinaryDecoder(int maxFrameLength) {
        if (maxFrameLength <= 0) {
            throw new IllegalArgumentException("maxFrameLength must be greater than 0");
        }
        this.maxFrameLength = maxFrameLength;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (in.readableBytes() < 6)
            return; // 至少魔数+长度

        int readerIndex = in.readerIndex();
        if (in.getByte(readerIndex) != MAGIC_0 || in.getByte(readerIndex + 1) != MAGIC_1) {
            // 魔数不匹配，可能是其他协议或错误数据
            in.skipBytes(in.readableBytes()); // 丢弃（或抛异常）
            ctx.close();
            return;
        }

        int length = in.getInt(readerIndex + 2);
        if (length < 0 || length > maxFrameLength) { // 安全校验
            ctx.close();
            return;
        }

        if (in.readableBytes() < 6 + length) {
            return; // 等待更多数据
        }

        in.skipBytes(6); // 跳过魔数+长度
        byte[] payload = new byte[length];
        in.readBytes(payload);
        out.add(payload); // 输出 byte[]
    }

    /**
     * 异常处理
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【解码器异常】: RawBinary解码失败: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

}
