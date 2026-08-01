package org.dw.cache.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.ParameterizedType;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CacheValueTypeTest {

    @Test
    void shouldCaptureNestedGenericType() {
        CacheValueType<Map<String, List<Long>>> valueType = new CacheValueType<>() {
        };

        assertThat(valueType.rawType()).isEqualTo(Map.class);
        assertThat(valueType.type()).isInstanceOf(ParameterizedType.class);
        assertThat(valueType.type().getTypeName())
            .isEqualTo("java.util.Map<java.lang.String, java.util.List<java.lang.Long>>");
    }

    @Test
    void shouldCreateTypeFromClass() {
        CacheValueType<String> valueType = CacheValueType.of(String.class);

        assertThat(valueType.type()).isEqualTo(String.class);
        assertThat(valueType.rawType()).isEqualTo(String.class);
    }

}
