package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import quick.start.boot.json.api.support.JsonObjectMapperFactory;

/**
 * 逻辑发布器 businessDigest 解析器测试。
 */
@ExtendWith(OutputCaptureExtension.class)
class PublisherBusinessDigestResolverTest {

    @Test
    void shouldWarnAndFallbackWhenTemplateMissing(CapturedOutput output) {
        PublisherBusinessDigestResolver resolver =
                new PublisherBusinessDigestResolver(JsonObjectMapperFactory.createDefaultMapper());
        ResolvedPublisherDefinition publisher = new ResolvedPublisherDefinition(
                "topic-a",
                "ORDER_PAID",
                "DEFAULT",
                "order-service",
                "orderPaid",
                "",
                false,
                java.time.Duration.ofSeconds(3),
                java.time.Duration.ofMinutes(6),
                java.time.Duration.ofMinutes(15),
                5
        );

        String first = resolver.resolve(publisher, "ORD-1", new Payload("demo"));
        String second = resolver.resolve(publisher, "ORD-1", new Payload("demo"));

        assertThat(first).isEqualTo(second);
        assertThat(output.getOut()).contains("未显式配置 businessDigestTemplate");
        assertThat(countOccurrences(output.getOut(), "未显式配置 businessDigestTemplate")).isEqualTo(1);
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

    record Payload(String content) {
    }
}
