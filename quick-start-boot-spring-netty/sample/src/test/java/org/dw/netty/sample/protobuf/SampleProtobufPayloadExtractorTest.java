package org.dw.netty.sample.protobuf;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.protocol.protobuf.generated.MessageEnvelopePayloadExtractor;
import org.junit.jupiter.api.Test;

class SampleProtobufPayloadExtractorTest {

    private static final Path MARKER_SOURCE = Path.of(
            "src/main/java/org/dw/netty/sample/protobuf/SampleMessageEnvelopeMarker.java");
    private static final Path GENERATED_SOURCE = Path.of(
            "target/generated-sources/annotations/org/dw/netty/api/protocol/protobuf/generated/"
                    + "MessageEnvelopePayloadExtractor.java");

    @Test
    void shouldGeneratePayloadExtractorFromSampleMarker() throws Exception {
        String markerSource = Files.readString(MARKER_SOURCE, StandardCharsets.UTF_8);
        String generatedSource = Files.readString(GENERATED_SOURCE, StandardCharsets.UTF_8);

        assertThat(markerSource)
                .contains("@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)");
        assertThat(generatedSource)
                .contains("package org.dw.netty.api.protocol.protobuf.generated;")
                .contains("public final class MessageEnvelopePayloadExtractor")
                .contains("public static GeneratedMessageV3 extract(MessageProto.MessageEnvelope envelope)");
        assertThat(Modifier.isFinal(MessageEnvelopePayloadExtractor.class.getModifiers())).isTrue();

        MessageProto.Heartbeat heartbeat = MessageProto.Heartbeat.newBuilder()
                .setAlive(true)
                .setClientId("sample-client")
                .setVersion("1.0.0")
                .build();
        MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.newBuilder()
                .setHeartbeat(heartbeat)
                .build();

        assertThat(MessageEnvelopePayloadExtractor.extract(envelope)).isSameAs(heartbeat);
    }
}
