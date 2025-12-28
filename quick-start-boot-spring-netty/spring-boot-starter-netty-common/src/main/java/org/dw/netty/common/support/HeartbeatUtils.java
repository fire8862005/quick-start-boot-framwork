package org.dw.netty.common.support;

import io.netty.buffer.ByteBuf;

public class HeartbeatUtils {

    public static boolean isPing(ByteBuf buf) {
        return buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == 0x01;
    }

    public static boolean isPong(ByteBuf buf) {
        return buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == 0x02;
    }
}