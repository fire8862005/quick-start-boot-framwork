package org.dw.netty.sample.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.junit.jupiter.api.Test;

class HeartbeatProtobufMapperTest {

    private final HeartbeatProtobufMapper mapper = new HeartbeatProtobufMapper();

    @Test
    void shouldMapHeartbeatPayloadToSampleMessage() {
        MessageProto.Heartbeat payload = MessageProto.Heartbeat.newBuilder()
                .setAlive(true)
                .setClientId("client-1")
                .setVersion("1.0.0")
                .build();

        HeartbeatMessage message = mapper.map(payload);

        assertThat(message.getClientId()).isEqualTo("client-1");
        assertThat(message.getVersion()).isEqualTo("1.0.0");
        assertThat(message.getStatus()).isEqualTo("alive");
    }

    @Test
    void shouldPreferExplicitStatusWhenProvided() {
        MessageProto.Heartbeat payload = MessageProto.Heartbeat.newBuilder()
                .setAlive(true)
                .setStatus("busy")
                .build();

        HeartbeatMessage message = mapper.map(payload);

        assertThat(message.getStatus()).isEqualTo("busy");
    }
}
