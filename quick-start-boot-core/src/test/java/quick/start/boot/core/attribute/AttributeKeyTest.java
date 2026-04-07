package quick.start.boot.core.attribute;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttributeKeyTest {

    @Test
    void shouldReuseSameInstanceWhenNameAndTypeMatch() {
        String keyName = "attribute.key.reuse";

        AttributeKey<String> first = AttributeKey.valueOf(keyName, String.class);
        AttributeKey<String> second = AttributeKey.valueOf(keyName, String.class);

        assertThat(second).isSameAs(first);
    }

    @Test
    void shouldFailFastWhenNameConflictsWithDifferentType() {
        String keyName = "attribute.key.conflict";
        AttributeKey.valueOf(keyName, String.class);

        assertThatThrownBy(() -> AttributeKey.valueOf(keyName, Integer.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AttributeKey name conflict")
                .hasMessageContaining(keyName);
    }

    @Test
    void shouldRejectBlankKeyName() {
        assertThatThrownBy(() -> AttributeKey.valueOf("   ", String.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name must not be blank");
    }

}
