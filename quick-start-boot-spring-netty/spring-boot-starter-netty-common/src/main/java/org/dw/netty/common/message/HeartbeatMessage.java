package org.dw.netty.common.message;

public final class HeartbeatMessage {
    public static final byte[] PING = new byte[]{0x01};
    public static final byte[] PONG = new byte[]{0x02};

    private HeartbeatMessage() {}
}