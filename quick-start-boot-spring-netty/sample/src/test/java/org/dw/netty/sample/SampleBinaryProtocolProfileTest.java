package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.dw.netty.sample.binary.SampleBinaryProtocolRecorder;
import org.dw.netty.sample.message.ExampleMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sample binary 协议 profile 冒烟测试。
 * <p>
 * 验证 `binary` profile 下，Raw Binary 帧可以经公开 mapper 转换成统一业务消息并进入处理器。
 */
@SpringBootTest(properties = {
        "server.port=0",
        "netty.server.port=9393",
        "netty.metrics.enabled=false",
        "netty.health-check-enabled=false",
        "netty.connection.mode=SIMPLE",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
})
@ActiveProfiles("binary")
class SampleBinaryProtocolProfileTest {

    private static final int SAMPLE_BINARY_PORT = 9393;

    @Autowired
    private SampleBinaryProtocolRecorder sampleBinaryProtocolRecorder;

    @BeforeEach
    void setUp() {
        sampleBinaryProtocolRecorder.clear();
    }

    @Test
    void shouldHandleBinaryProtocolMessageThroughPublicMapper() throws Exception {
        byte[] payload = "example|9|hello binary profile".getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket("localhost", SAMPLE_BINARY_PORT);
             OutputStream outputStream = socket.getOutputStream()) {
            outputStream.write(rawBinaryFrame(payload));
            outputStream.flush();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline && sampleBinaryProtocolRecorder.snapshot().isEmpty()) {
            Thread.sleep(50);
        }

        assertThat(sampleBinaryProtocolRecorder.snapshot()).hasSize(1);
        ExampleMessage message = sampleBinaryProtocolRecorder.snapshot().get(0);
        assertThat(message.getPriority()).isEqualTo(9);
        assertThat(message.getContent()).isEqualTo("hello binary profile");
    }

    private byte[] rawBinaryFrame(byte[] payload) {
        // Raw Binary 帧格式由框架定义为 [0xB1][0xB2][length:4B][payload]。
        ByteBuffer buffer = ByteBuffer.allocate(6 + payload.length);
        buffer.put((byte) 0xB1);
        buffer.put((byte) 0xB2);
        buffer.putInt(payload.length);
        buffer.put(payload);
        return buffer.array();
    }
}
