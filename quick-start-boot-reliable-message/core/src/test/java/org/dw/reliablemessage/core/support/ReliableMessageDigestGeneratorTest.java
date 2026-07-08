package org.dw.reliablemessage.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.model.generated.ReliableMessageMapper;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * 消息摘要生成器测试。
 */
class ReliableMessageDigestGeneratorTest {

    @Test
    void shouldPreferBusinessDigestWhenPresent() {
        ReliableMessageDigestGenerator digestGenerator = newDigestGenerator();
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        message.setBusinessDigest("stable-business-digest");
        message.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", Instant.now()));

        assertThat(digestGenerator.generate(message)).isEqualTo("stable-business-digest");
    }

    @Test
    void shouldGenerateSameDigestForSameMessageContentWithoutBusinessDigest() {
        ReliableMessageDigestGenerator digestGenerator = newDigestGenerator();
        Instant createdAt = Instant.parse("2026-03-23T00:00:00Z");
        ReliableMessage<String> first = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        first.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", createdAt));
        ReliableMessage<String> second = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        second.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", createdAt));

        assertThat(digestGenerator.generate(first)).isEqualTo(digestGenerator.generate(second));
    }

    @Test
    void shouldIgnoreVolatileHeaderFieldsWhenUsingFallbackDigest() {
        ReliableMessageDigestGenerator digestGenerator = newDigestGenerator();
        ReliableMessage<String> first = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        first.setHeader(new ReliableMessageHeader(
                "message-1",
                "message-1",
                "source",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:00:00Z")
        ));
        ReliableMessage<String> second = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        second.setHeader(new ReliableMessageHeader(
                "message-2",
                "message-2",
                "source",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:01:00Z")
        ));

        assertThat(digestGenerator.generate(first)).isEqualTo(digestGenerator.generate(second));
    }

    @Test
    void shouldKeepFallbackDigestPayloadSemanticsStable() {
        ReliableMessageDigestGenerator digestGenerator = newDigestGenerator();
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        message.setHeader(new ReliableMessageHeader(
                "message-1",
                "source-message-1",
                "source",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:00:00Z")
        ));

        assertThat(digestGenerator.generate(message))
                .isEqualTo("88edbf590ede52fa6696399f53fdbb409c5c0fd9aa0cf86b1ae65f0d85ffc0e8");
    }

    @Test
    void shouldKeepHeaderBodyAndPayloadTypeWhenDeserializingTypedMessage() {
        ReliableMessageDigestGenerator digestGenerator = newDigestGenerator();
        ReliableMessage<SamplePayload> source = ReliableMessage.of(
                "topic-a",
                "TYPE",
                "DEFAULT",
                "ORD-1",
                new SamplePayload("created", 7)
        );
        ReliableMessageHeader header = new ReliableMessageHeader(
                "message-1",
                "source-message-1",
                "source",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:00:00Z")
        );
        source.setStatus(ReliableMessageStatus.NORMAL);
        source.setDigest("existing-digest");
        source.setBusinessDigest("business-digest");
        source.setHeader(header);

        ReliableMessage<SamplePayload> typedMessage = digestGenerator.deserialize(
                digestGenerator.serialize(source),
                SamplePayload.class
        );

        assertThat(typedMessage.getTopic()).isEqualTo("topic-a");
        assertThat(typedMessage.getType()).isEqualTo("TYPE");
        assertThat(typedMessage.getSubtype()).isEqualTo("DEFAULT");
        assertThat(typedMessage.getStatus()).isEqualTo(ReliableMessageStatus.NORMAL);
        assertThat(typedMessage.getDigest()).isEqualTo("existing-digest");
        assertThat(typedMessage.getBusinessDigest()).isEqualTo("business-digest");
        assertThat(typedMessage.getHeader()).isEqualTo(header);
        assertThat(typedMessage.getMessageKey()).isEqualTo("ORD-1");
        assertThat(typedMessage.getPayload()).isEqualTo(new SamplePayload("created", 7));
    }

    private com.fasterxml.jackson.databind.ObjectMapper newObjectMapper() {
        return JsonObjectMapperFactory.createDefaultMapper();
    }

    private ReliableMessageDigestGenerator newDigestGenerator() {
        return new ReliableMessageDigestGenerator(newObjectMapper(), messageMapper());
    }

    private ReliableMessageMapper messageMapper() {
        return Mappers.getMapper(ReliableMessageMapper.class);
    }

    private record SamplePayload(String name, int quantity) {
    }
}
