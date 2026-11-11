package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class UploadScopePolicyTest {

    @Test
    void scopeSyntaxHasExplicitBoundariesAndDoesNotNormalizeIdentity() {
        assertThat(UploadScopePolicy.requireValid("tenant:42/user:7")).isEqualTo("tenant:42/user:7");
        assertThat(UploadScopePolicy.requireValid("a".repeat(128))).hasSize(128);
        assertThat(UploadScopePolicy.requireValid("1")).isEqualTo("1");
        for (String invalid : new String[] { null, "", " ", " tenant", "tenant ", "tenant\n2", "../tenant",
                "a".repeat(129) }) {
            assertThatThrownBy(() -> UploadScopePolicy.requireValid(invalid))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void allowListIsOptionalButWhenConfiguredRejectsUnknownScopes() {
        var unrestricted = new UploadScopeProperties(List.of()).policy();
        assertThatCode(() -> unrestricted.check("tenant:1")).doesNotThrowAnyException();
        assertThatThrownBy(() -> unrestricted.check(" tenant")).isInstanceOf(IllegalArgumentException.class);
        var allowed = new UploadScopeProperties(List.of("tenant:1", "tenant:1"));
        assertThat(allowed.allowed()).containsExactly("tenant:1");
        assertThatCode(() -> allowed.policy().check("tenant:1")).doesNotThrowAnyException();
        assertThatThrownBy(() -> allowed.policy().check("tenant:2")).isInstanceOf(IllegalArgumentException.class);
    }

}
