package org.dw.mqtt.benchmark.support;

import java.nio.ByteBuffer;
import java.util.Arrays;

import org.dw.mqtt.benchmark.app.BenchmarkInboundMessage;

/**
 * benchmark 载荷编解码器。
 */
public final class BenchmarkPayloadCodec {

    private static final int TIMESTAMP_BYTES = Long.BYTES;

    private BenchmarkPayloadCodec() {
    }

    /**
     * 生成固定大小的 benchmark 载荷。
     */
    public static byte[] encode(long sentAtNanos, int messageSizeBytes) {
        int normalizedSize = Math.max(messageSizeBytes, TIMESTAMP_BYTES);
        byte[] payload = new byte[normalizedSize];
        ByteBuffer.wrap(payload).putLong(sentAtNanos);
        if (normalizedSize > TIMESTAMP_BYTES) {
            Arrays.fill(payload, TIMESTAMP_BYTES, normalizedSize, (byte) 'A');
        }
        return payload;
    }

    /**
     * 从二进制 payload 中解析发送时间戳。
     */
    public static BenchmarkInboundMessage decode(byte[] payload) {
        if (payload == null || payload.length < TIMESTAMP_BYTES) {
            throw new IllegalArgumentException("benchmark payload 至少需要包含 8 字节发送时间戳");
        }
        ByteBuffer byteBuffer = ByteBuffer.wrap(payload);
        return new BenchmarkInboundMessage(byteBuffer.getLong(), payload.length - TIMESTAMP_BYTES);
    }
}
