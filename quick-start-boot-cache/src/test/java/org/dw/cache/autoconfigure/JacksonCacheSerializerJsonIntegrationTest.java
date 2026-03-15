package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.spi.impl.JacksonCacheSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.json.autoconfigure.JsonAutoConfiguration;

class JacksonCacheSerializerJsonIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, JsonAutoConfiguration.class))
            .withUserConfiguration(CacheSerializerConfiguration.class);

    @Test
    void shouldReuseUnifiedObjectMapperForCacheSerialization() {
        contextRunner.run(context -> {
            JacksonCacheSerializer serializer = context.getBean(JacksonCacheSerializer.class);

            byte[] bytes = serializer.serialize(new CachePayload(9007199254740992L, "payload"));
            String json = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            CachePayload restored = serializer.deserialize(bytes, CachePayload.class);

            assertThat(json).contains("\"id\":\"9007199254740992\"");
            assertThat(restored.id()).isEqualTo(9007199254740992L);
            assertThat(restored.name()).isEqualTo("payload");
        });
    }

    record CachePayload(Long id, String name) {
    }

    @Configuration(proxyBeanMethods = false)
    static class CacheSerializerConfiguration {

        @Bean
        JacksonCacheSerializer jacksonCacheSerializer(ObjectMapper objectMapper) {
            return new JacksonCacheSerializer(objectMapper);
        }
    }
}
