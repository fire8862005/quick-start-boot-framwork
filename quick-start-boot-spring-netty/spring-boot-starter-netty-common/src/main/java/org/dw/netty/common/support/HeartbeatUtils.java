package org.dw.netty.common.support;

import io.netty.buffer.ByteBuf;

/**
 * 心跳字节判定工具。
 * <p>
 * 当前约定极简心跳协议：
 * - `0x01` 表示 ping
 * - `0x02` 表示 pong
 */
public class HeartbeatUtils {

    public static boolean isPing(ByteBuf buf) {
        return buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == 0x01;
    }

    public static boolean isPong(ByteBuf buf) {
        return buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == 0x02;
    }
}
