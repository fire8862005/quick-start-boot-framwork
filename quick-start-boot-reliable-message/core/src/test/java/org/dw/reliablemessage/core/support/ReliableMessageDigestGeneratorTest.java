package org.dw.reliablemessage.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * 消息摘要生成器测试。
 */
class ReliableMessageDigestGeneratorTest {

    @Test
    void shouldPreferBusinessDigestWhenPresent() {
        ReliableMessageDigestGenerator digestGenerator = new ReliableMessageDigestGenerator(newObjectMapper());
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        message.setBusinessDigest("stable-business-digest");
        message.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", Instant.now()));

        assertThat(digestGenerator.generate(message)).isEqualTo("stable-business-digest");
    }

    @Test
    void shouldGenerateSameDigestForSameMessageContentWithoutBusinessDigest() {
        ReliableMessageDigestGenerator digestGenerator = new ReliableMessageDigestGenerator(newObjectMapper());
        Instant createdAt = Instant.parse("2026-03-23T00:00:00Z");
        ReliableMessage<String> first = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        first.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", createdAt));
        ReliableMessage<String> second = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        second.setHeader(new ReliableMessageHeader("message-1", "message-1", "source", "127.0.0.1", createdAt));

        assertThat(digestGenerator.generate(first)).isEqualTo(digestGenerator.generate(second));
    }

    @Test
    void shouldIgnoreVolatileHeaderFieldsWhenUsingFallbackDigest() {
        ReliableMessageDigestGenerator digestGenerator = new ReliableMessageDigestGenerator(newObjectMapper());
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

    private com.fasterxml.jackson.databind.ObjectMapper newObjectMapper() {
        return JsonObjectMapperFactory.createDefaultMapper();
    }
}
