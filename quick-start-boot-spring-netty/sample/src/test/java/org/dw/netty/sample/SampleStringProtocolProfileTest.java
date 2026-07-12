package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.dw.netty.sample.string.SampleStringProtocolRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sample string 协议 profile 冒烟测试。
 * <p>
 * 验证 `string` profile 下，内置 string 协议可以把换行文本帧分发到公开 StringMessage 处理器。
 */
@SpringBootTest(properties = {
        "server.port=0",
        "netty.server.port=9292",
        "netty.metrics.enabled=false",
        "netty.health-check-enabled=false",
        "netty.connection.mode=SIMPLE",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
})
@ActiveProfiles("string")
class SampleStringProtocolProfileTest {

    private static final int SAMPLE_STRING_PORT = 9292;

    @Autowired
    private SampleStringProtocolRecorder sampleStringProtocolRecorder;

    @BeforeEach
    void setUp() {
        sampleStringProtocolRecorder.clear();
    }

    @Test
    void shouldHandleStringProtocolMessageThroughPublicMessageType() throws Exception {
        try (Socket socket = new Socket("localhost", SAMPLE_STRING_PORT);
             OutputStream outputStream = socket.getOutputStream()) {
            outputStream.write("hello string profile\n".getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline && sampleStringProtocolRecorder.snapshot().isEmpty()) {
            Thread.sleep(50);
        }

        assertThat(sampleStringProtocolRecorder.snapshot()).hasSize(1);
        assertThat(sampleStringProtocolRecorder.snapshot().get(0).getContent()).isEqualTo("hello string profile");
    }
}
