package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.time.Duration;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.protobuf.SampleProtobufProtocolRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sample protobuf 协议 profile 冒烟测试。
 * <p>
 * 验证 `protobuf` profile 下，PB 魔数长度帧可以解出 MessageEnvelope，并映射为统一 HeartbeatMessage。
 */
@SpringBootTest(properties = {
        "server.port=0",
        "netty.server.port=9494",
        "netty.metrics.enabled=false",
        "netty.health-check-enabled=false",
        "netty.connection.mode=SIMPLE",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
})
@ActiveProfiles("protobuf")
class SampleProtobufProtocolProfileTest {

    private static final int SAMPLE_PROTOBUF_PORT = 9494;

    @Autowired
    private SampleProtobufProtocolRecorder sampleProtobufProtocolRecorder;

    @BeforeEach
    void setUp() {
        sampleProtobufProtocolRecorder.clear();
    }

    @Test
    void shouldHandleProtobufProtocolMessageThroughPublicMapper() throws Exception {
        MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.newBuilder()
                .setId("pb-sample-1")
                .setTraceId("trace-pb-sample-1")
                .setTimestamp(System.currentTimeMillis())
                .setHeartbeat(MessageProto.Heartbeat.newBuilder()
                        .setClientId("client-protobuf")
                        .setVersion("1.0.0")
                        .setStatus("alive")
                        .build())
                .build();

        try (Socket socket = new Socket("localhost", SAMPLE_PROTOBUF_PORT);
             OutputStream outputStream = socket.getOutputStream()) {
            outputStream.write(protobufFrame(envelope.toByteArray()));
            outputStream.flush();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline && sampleProtobufProtocolRecorder.snapshot().isEmpty()) {
            Thread.sleep(50);
        }

        assertThat(sampleProtobufProtocolRecorder.snapshot()).hasSize(1);
        HeartbeatMessage message = sampleProtobufProtocolRecorder.snapshot().get(0);
        assertThat(message.getClientId()).isEqualTo("client-protobuf");
        assertThat(message.getVersion()).isEqualTo("1.0.0");
        assertThat(message.getStatus()).isEqualTo("alive");
    }

    private byte[] protobufFrame(byte[] payload) {
        // Protobuf 帧格式由框架定义为 [0x50][0x42][length:4B][payload]。
        ByteBuffer buffer = ByteBuffer.allocate(6 + payload.length);
        buffer.put((byte) 0x50);
        buffer.put((byte) 0x42);
        buffer.putInt(payload.length);
        buffer.put(payload);
        return buffer.array();
    }
}
