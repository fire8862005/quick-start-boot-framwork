package org.dw.netty.api.message;

/**
 * 心跳协议字节常量。
 */
public final class HeartbeatMessage {

    public static final byte[] PING = new byte[] { 0x01 };

    public static final byte[] PONG = new byte[] { 0x02 };

    private HeartbeatMessage() {
    }

}
