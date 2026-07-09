package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.dw.netty.core.server.NettyServer;
import org.dw.netty.sample.custom.SampleCustomProtocolRecorder;
import org.dw.netty.sample.message.ExampleMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sample 自定义协议 profile 冒烟测试。
 * <p>
 * 验证 `custom` profile 下，应用可以通过公开协议 SPI 跑通一个最小自定义协议闭环。
 */
@SpringBootTest(properties = {
        "server.port=0",
        "netty.server.port=9191",
        "netty.metrics.enabled=false",
        "netty.health-check-enabled=false",
        "netty.connection.mode=SIMPLE",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
})
@ActiveProfiles("custom")
class SampleCustomProtocolProfileTest {

    @Autowired
    private SampleCustomProtocolRecorder sampleCustomProtocolRecorder;

    @Autowired
    private NettyServer nettyServer;

    @BeforeEach
    void setUp() {
        sampleCustomProtocolRecorder.clear();
    }

    @Test
    void shouldHandleCustomProtocolMessageThroughPublicSpi() throws Exception {
        try (Socket socket = new Socket(nettyServer.getHost(), nettyServer.getPort());
             OutputStream outputStream = socket.getOutputStream()) {
            outputStream.write("example|7|hello custom profile\n".getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline && sampleCustomProtocolRecorder.snapshot().isEmpty()) {
            Thread.sleep(50);
        }

        assertThat(sampleCustomProtocolRecorder.snapshot()).hasSize(1);
        ExampleMessage message = sampleCustomProtocolRecorder.snapshot().get(0);
        assertThat(message.getPriority()).isEqualTo(7);
        assertThat(message.getContent()).isEqualTo("hello custom profile");
    }
}
