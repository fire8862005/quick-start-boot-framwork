package quick.start.boot.json.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import quick.start.boot.json.api.exception.JsonDeserializeException;
import quick.start.boot.json.core.support.DefaultJsonOperations;
import quick.start.boot.json.core.support.DefaultJsonSupportModule;
import quick.start.boot.json.core.support.JsonSubtypeRegistrationService;

class DefaultJsonOperationsTest {

    private final DefaultJsonOperations jsonOperations =
            new DefaultJsonOperations(new ObjectMapper().registerModule(new DefaultJsonSupportModule(true)));

    @Test
    void shouldSerializeLargeNumbersAsString() {
        NumberPayload payload = new NumberPayload(
                9007199254740992L,
                new BigInteger("9007199254740993"),
                new BigDecimal("99.12"));

        String json = jsonOperations.toJson(payload);

        assertThat(json).contains("\"id\":\"9007199254740992\"");
        assertThat(json).contains("\"counter\":\"9007199254740993\"");
        assertThat(json).contains("\"amount\":\"99.12\"");
    }

    @Test
    void shouldReadComplexGenericContent() {
        String json = "[{\"name\":\"alpha\",\"value\":1}]";

        List<Map<String, Object>> result = jsonOperations.fromJson(json, new TypeReference<>() {
        });

        assertThat(result).hasSize(1);
        assertThat(result.get(0)).containsEntry("name", "alpha");
    }

    @Test
    void shouldCopyAndConvertObject() {
        SimplePayload payload = new SimplePayload("demo", 7);

        SimplePayload copied = jsonOperations.copy(payload, SimplePayload.class);
        Map<String, Object> converted = jsonOperations.convert(payload, new TypeReference<>() {
        });

        assertThat(copied).isEqualTo(payload);
        assertThat(converted).containsEntry("name", "demo");
        assertThat(converted).containsEntry("count", 7);
    }

    @Test
    void shouldThrowJsonDeserializeExceptionForInvalidJson() {
        assertThatThrownBy(() -> jsonOperations.fromJson("{bad json}", SimplePayload.class))
                .isInstanceOf(JsonDeserializeException.class)
                .hasMessageContaining("JSON 字符串反序列化失败");
    }

    @Test
    void shouldRegisterSubtypeAndDeserialize() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonSubtypeRegistrationService service = new JsonSubtypeRegistrationService();
        service.register(mapper, List.of(() -> List.of(
                new com.fasterxml.jackson.databind.jsontype.NamedType(TestMessage.class, "test-message"))));

        TestBaseMessage message = mapper.readValue(
                "{\"messageType\":\"test-message\",\"content\":\"hello\"}",
                TestBaseMessage.class);

        assertThat(message).isInstanceOf(TestMessage.class);
        assertThat(((TestMessage) message).content()).isEqualTo("hello");
    }

    record NumberPayload(Long id, BigInteger counter, BigDecimal amount) {
    }

    record SimplePayload(String name, int count) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "messageType")
    private interface TestBaseMessage {
    }

    private record TestMessage(String content) implements TestBaseMessage {
    }
}
