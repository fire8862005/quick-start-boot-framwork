package org.dw.cache.core.metadata;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;

import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.junit.jupiter.api.Test;

class SpelValueEvaluatorTest {

    @Test
    void shouldThrowWhenSpelIsInvalid() throws Exception {
        CacheMetadataResolver resolver = new CacheMetadataResolver();
        SpelValueEvaluator evaluator = new SpelValueEvaluator();
        Method method = InvalidService.class.getDeclaredMethod("find", String.class);
        CacheOperationDescriptor descriptor = resolver.resolveCacheable(method);

        assertThatThrownBy(() -> evaluator.resolve(descriptor, method, new Object[]{"42"}, null))
                .isInstanceOf(CacheConfigurationException.class)
                .hasMessageContaining("缓存表达式解析失败");
    }

    static class InvalidService {

        @QuickCacheable(cacheName = "user", key = "#missing..value")
        String find(String id) {
            return id;
        }
    }
}
