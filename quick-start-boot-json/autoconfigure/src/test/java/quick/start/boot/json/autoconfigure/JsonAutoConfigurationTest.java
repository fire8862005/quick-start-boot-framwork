package quick.start.boot.json.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.json.api.JsonOperations;

class JsonAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, JsonAutoConfiguration.class));

    @Test
    void shouldCreateJsonOperationsAndApplyJacksonRules() {
        contextRunner
            .withPropertyValues("quick.start.boot.json.local-date-time-format=yyyy/MM/dd HH:mm",
                    "quick.start.boot.json.pretty-print=true")
            .run(context -> {
                JsonOperations jsonOperations = context.getBean(JsonOperations.class);
                ObjectMapper objectMapper = context.getBean(ObjectMapper.class);
                String serialized = objectMapper
                    .writeValueAsString(new DatePayload(9007199254740992L, LocalDateTime.of(2026, 3, 15, 9, 30)));

                assertThat(jsonOperations).isNotNull();
                assertThat(serialized).contains("\"id\"").contains("9007199254740992").contains("2026/03/15 09:30");
            });
    }

    @Test
    void shouldRespectCustomJsonOperationsBean() {
        contextRunner.withUserConfiguration(CustomJsonOperationsConfiguration.class)
            .run(context -> assertThat(context.getBean(JsonOperations.class))
                .isSameAs(context.getBean("customJsonOperations")));
    }

    @Test
    void shouldExposeAutoConfigurationImports() {
        assertThat(Thread.currentThread()
            .getContextClassLoader()
            .getResource("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports"))
            .isNotNull();
    }

    record DatePayload(Long id, LocalDateTime createdAt) {
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomJsonOperationsConfiguration {

        @Bean("customJsonOperations")
        JsonOperations customJsonOperations() {
            return new JsonOperations() {
                @Override
                public String toJson(Object value) {
                    return "custom";
                }

                @Override
                public byte[] toBytes(Object value) {
                    return new byte[0];
                }

                @Override
                public <T> T fromJson(String content, Class<T> type) {
                    return null;
                }

                @Override
                public <T> T fromJson(String content, com.fasterxml.jackson.core.type.TypeReference<T> typeReference) {
                    return null;
                }

                @Override
                public <T> T fromBytes(byte[] bytes, Class<T> type) {
                    return null;
                }

                @Override
                public <T> T fromBytes(byte[] bytes, com.fasterxml.jackson.core.type.TypeReference<T> typeReference) {
                    return null;
                }

                @Override
                public <T> T convert(Object source, Class<T> type) {
                    return null;
                }

                @Override
                public <T> T convert(Object source, com.fasterxml.jackson.core.type.TypeReference<T> typeReference) {
                    return null;
                }

                @Override
                public com.fasterxml.jackson.databind.JsonNode readTree(String content) {
                    return null;
                }

                @Override
                public <T> T copy(T source, Class<T> type) {
                    return null;
                }

                @Override
                public <T> T copy(T source, com.fasterxml.jackson.core.type.TypeReference<T> typeReference) {
                    return null;
                }

                @Override
                public com.fasterxml.jackson.databind.ObjectMapper rawMapper() {
                    return new com.fasterxml.jackson.databind.ObjectMapper();
                }
            };
        }

    }

}
