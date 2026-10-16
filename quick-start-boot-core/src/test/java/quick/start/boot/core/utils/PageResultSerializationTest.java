package quick.start.boot.core.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageResultSerializationTest {

    @Test
    void keepsExceptionInProcessButExcludesItFromJson() throws Exception {
        IllegalStateException error = new IllegalStateException("secret-password");
        PageResult<String> result = PageResult.<String>builder().code(500).msg("失败").error(error).build();

        assertThat(result.getError()).isSameAs(error);
        assertThat(result.map(String::length).getError()).isSameAs(error);
        assertThat(new ObjectMapper().writeValueAsString(result)).doesNotContain("error", "secret-password",
                "stackTrace", "cause");
    }

}
