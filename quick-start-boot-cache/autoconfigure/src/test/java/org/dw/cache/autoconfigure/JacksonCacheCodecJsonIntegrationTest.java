package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.autoconfigure.support.JacksonCacheCodec;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import quick.start.boot.json.autoconfigure.JsonAutoConfiguration;

class JacksonCacheCodecJsonIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, JsonAutoConfiguration.class,
                QuickCacheCodecAutoConfiguration.class, QuickCacheCoreAutoConfiguration.class));

    @Test
    void shouldReuseUnifiedObjectMapperFromQuickStartBootJson() {
        contextRunner.run(context -> {
            JacksonCacheCodec codec = context.getBean(JacksonCacheCodec.class);

            byte[] bytes = codec.encode(CacheEntry.of(new Payload(9007199254740992L, "payload")));
            String json = new String(bytes, StandardCharsets.UTF_8);
            CacheEntry restored = codec.decode(bytes, CacheValueType.of(Payload.class));

            assertThat(json).contains("\"formatVersion\":1");
            assertThat(json).contains("\"id\":\"9007199254740992\"");
            assertThat(restored.getValue()).isEqualTo(new Payload(9007199254740992L, "payload"));
        });
    }

    record Payload(Long id, String name) {
    }

}
