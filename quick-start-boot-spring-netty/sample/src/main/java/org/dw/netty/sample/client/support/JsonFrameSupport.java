package org.dw.netty.sample.client.support;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * `json` 协议帧工具。
 * <p>
 * 帧格式为：4 字节大端长度头 + UTF-8 JSON 负载。
 */
public final class JsonFrameSupport {

    private static final int MAX_FRAME_LENGTH = 1024 * 1024;

    private JsonFrameSupport() {
    }

    public static void writeFrame(OutputStream outputStream, byte[] payload) throws IOException {
        outputStream.write(encode(payload));
        outputStream.flush();
    }

    public static byte[] encode(byte[] payload) {
        // Sample 的 JSON 协议固定采用 4 字节大端长度头，便于和服务端 LengthFieldBasedFrameDecoder 对齐。
        ByteBuffer buffer = ByteBuffer.allocate(4 + payload.length);
        buffer.putInt(payload.length);
        buffer.put(payload);
        return buffer.array();
    }

    public static String readFrameAsString(InputStream inputStream) throws IOException {
        return new String(readFrame(inputStream), StandardCharsets.UTF_8);
    }

    public static byte[] readFrame(InputStream inputStream) throws IOException {
        byte[] header = inputStream.readNBytes(4);
        if (header.length == 0) {
            throw new EOFException("连接已关闭，未读取到长度头");
        }
        if (header.length < 4) {
            throw new EOFException("读取长度头不完整");
        }

        int length = ByteBuffer.wrap(header).getInt();
        if (length < 0 || length > MAX_FRAME_LENGTH) {
            throw new IOException("非法帧长度: " + length);
        }

        // 读取长度头后必须严格再读满 payload，避免半包被误当成完整 JSON 消息。
        byte[] payload = inputStream.readNBytes(length);
        if (payload.length < length) {
            throw new EOFException("消息体读取不完整");
        }
        return payload;
    }

}
