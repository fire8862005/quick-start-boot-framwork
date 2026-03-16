package quick.start.boot.json.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.NamedType;

import org.junit.jupiter.api.Test;

import quick.start.boot.json.api.exception.JsonSubtypeRegistrationException;
import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;
import quick.start.boot.json.core.support.JsonSubtypeRegistrationService;

class JsonSubtypeRegistrationServiceTest {

    @Test
    void shouldRejectDuplicateSubtypeNames() {
        JsonSubtypeRegistrationService service = new JsonSubtypeRegistrationService();
        JsonSubtypeRegistrar first = () -> List.of(new NamedType(FirstType.class, "duplicated"));
        JsonSubtypeRegistrar second = () -> List.of(new NamedType(SecondType.class, "duplicated"));

        assertThatThrownBy(() -> service.register(new ObjectMapper(), List.of(first, second)))
                .isInstanceOf(JsonSubtypeRegistrationException.class)
                .hasMessageContaining("重复的 JSON 多态名称");
    }

    private static final class FirstType {
    }

    private static final class SecondType {
    }
}
