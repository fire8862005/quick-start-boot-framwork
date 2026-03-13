package org.dw.netty.core.handle.in;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;
import org.junit.jupiter.api.Test;

import io.netty.channel.embedded.EmbeddedChannel;

class ProtobufToMessageConverterTest {

    @Test
    void shouldFailWhenEnvelopePayloadIsMissing() {
        EmbeddedChannel channel = new EmbeddedChannel(new ProtobufToMessageConverter(new ProtocolMessageMapperRegistry()));

        MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.newBuilder()
                .setId("missing-payload")
                .setTraceId("trace-1")
                .setTimestamp(System.currentTimeMillis())
                .build();

        assertThatThrownBy(() -> channel.writeInbound(envelope))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown or missing payload");
    }
}
