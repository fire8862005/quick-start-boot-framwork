package org.dw.reliablemessage.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.model.generated.ReliableMessageMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * 可靠消息标准化器测试。
 */
@ExtendWith(OutputCaptureExtension.class)
class ReliableMessageNormalizerTest {

    @Test
    void shouldWarnOnceWhenFallbackDigestIsUsed(CapturedOutput output) {
        ReliableMessageNormalizer normalizer = newNormalizer("order-service");
        ReliableMessage<String> first = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        ReliableMessage<String> second = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-2", "payload");

        normalizer.normalize(first);
        normalizer.normalize(second);

        assertThat(output.getOut()).contains("未显式设置 businessDigest");
        assertThat(countOccurrences(output.getOut(), "未显式设置 businessDigest")).isEqualTo(1);
    }

    @Test
    void shouldNotWarnWhenBusinessDigestIsProvided(CapturedOutput output) {
        ReliableMessageNormalizer normalizer = newNormalizer("order-service");
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        message.setBusinessDigest("stable-business-digest");

        normalizer.normalize(message);

        assertThat(output.getOut()).doesNotContain("未显式设置 businessDigest");
    }

    @Test
    void shouldGenerateReliableMessageMapperForCoreConversions() throws Exception {
        assertThat(Class.forName("org.dw.reliablemessage.api.model.generated.ReliableMessageMapper")).isNotNull();
    }

    @Test
    void shouldKeepHeaderPayloadAndDigestSemanticsWhenNormalizing() {
        ReliableMessageNormalizer normalizer = newNormalizer("order-service");
        SamplePayload payload = new SamplePayload("created", 7);
        ReliableMessage<SamplePayload> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", " ", payload);
        message.setHeader(new ReliableMessageHeader(
                "message-1",
                " ",
                " ",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:00:00Z")
        ));
        message.setDigest("existing-digest");

        ReliableMessage<?> normalized = normalizer.normalize(message);

        assertThat(normalized.getTopic()).isEqualTo("topic-a");
        assertThat(normalized.getType()).isEqualTo("TYPE");
        assertThat(normalized.getSubtype()).isEqualTo("DEFAULT");
        assertThat(normalized.getStatus()).isEqualTo(ReliableMessageStatus.READY);
        assertThat(normalized.getDigest()).isEqualTo("existing-digest");
        assertThat(normalized.getMessageKey()).isEqualTo("message-1");
        assertThat(normalized.getPayload()).isSameAs(payload);
        assertThat(normalized.getHeader()).isEqualTo(new ReliableMessageHeader(
                "message-1",
                "message-1",
                "order-service",
                "127.0.0.1",
                Instant.parse("2026-03-23T00:00:00Z")
        ));
    }

    private int countOccurrences(String text, String pattern) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(pattern, index)) >= 0) {
            count++;
            index += pattern.length();
        }
        return count;
    }

    private ReliableMessageNormalizer newNormalizer(String sourceSystem) {
        ReliableMessageMapper messageMapper = messageMapper();
        return new ReliableMessageNormalizer(
                new ReliableMessageDigestGenerator(JsonObjectMapperFactory.createDefaultMapper(), messageMapper),
                messageMapper,
                sourceSystem
        );
    }

    private ReliableMessageMapper messageMapper() {
        return Mappers.getMapper(ReliableMessageMapper.class);
    }

    private record SamplePayload(String name, int quantity) {
    }
}
