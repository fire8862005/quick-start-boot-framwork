package org.dw.netty.core.protocol.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.protocol.protobuf.generated.MessageEnvelopePayloadExtractor;
import org.junit.jupiter.api.Test;

class ProtobufPayloadExtractorWiringTest {

    private static final String GENERATED_EXTRACTOR_NAME =
            "org.dw.netty.api.protocol.protobuf.generated.MessageEnvelopePayloadExtractor";

    @Test
    void shouldWireEnvelopeMarkerToGeneratedPayloadExtractor() throws Exception {
        String markerSource = Files.readString(Path.of(
                "src/main/java/org/dw/netty/core/protocol/support/EnvelopeMarker.java"), StandardCharsets.UTF_8);
        String generatedSource = Files.readString(Path.of(
                "target/generated-sources/annotations/org/dw/netty/api/protocol/protobuf/generated/"
                        + "MessageEnvelopePayloadExtractor.java"), StandardCharsets.UTF_8);

        assertThat(markerSource)
                .contains("@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)");
        assertThat(generatedSource)
                .contains("package org.dw.netty.api.protocol.protobuf.generated;")
                .contains("public final class MessageEnvelopePayloadExtractor")
                .contains("public static GeneratedMessageV3 extract(MessageProto.MessageEnvelope envelope)");
        assertThat(Class.forName(GENERATED_EXTRACTOR_NAME))
                .isSameAs(MessageEnvelopePayloadExtractor.class);
        assertThat(Modifier.isFinal(MessageEnvelopePayloadExtractor.class.getModifiers())).isTrue();

        MessageProto.Heartbeat heartbeat = MessageProto.Heartbeat.newBuilder()
                .setClientId("client-1")
                .build();
        MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.newBuilder()
                .setHeartbeat(heartbeat)
                .build();

        assertThat(MessageEnvelopePayloadExtractor.extract(envelope)).isSameAs(heartbeat);
    }
}
