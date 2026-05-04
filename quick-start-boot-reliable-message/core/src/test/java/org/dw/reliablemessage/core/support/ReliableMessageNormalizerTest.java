package org.dw.reliablemessage.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
        ReliableMessageNormalizer normalizer = new ReliableMessageNormalizer(
                new ReliableMessageDigestGenerator(JsonObjectMapperFactory.createDefaultMapper()),
                "order-service"
        );
        ReliableMessage<String> first = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        ReliableMessage<String> second = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-2", "payload");

        normalizer.normalize(first);
        normalizer.normalize(second);

        assertThat(output.getOut()).contains("未显式设置 businessDigest");
        assertThat(countOccurrences(output.getOut(), "未显式设置 businessDigest")).isEqualTo(1);
    }

    @Test
    void shouldNotWarnWhenBusinessDigestIsProvided(CapturedOutput output) {
        ReliableMessageNormalizer normalizer = new ReliableMessageNormalizer(
                new ReliableMessageDigestGenerator(JsonObjectMapperFactory.createDefaultMapper()),
                "order-service"
        );
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "ORD-1", "payload");
        message.setBusinessDigest("stable-business-digest");

        normalizer.normalize(message);

        assertThat(output.getOut()).doesNotContain("未显式设置 businessDigest");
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
}
