package org.dw.cache.core.metadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.junit.jupiter.api.Test;

/**
 * A6 回归测试：condition / unless 非 Boolean 表达式在启动期（静态非布尔字面量）与运行期（非 Boolean 求值结果）均快速失败。
 */
class SpelValueEvaluatorContractTest {

    private final CacheMetadataResolver metadataResolver = new CacheMetadataResolver();

    private final SpelValueEvaluator evaluator = new SpelValueEvaluator();

    @Test
    void shouldFailValidationForStaticNonBooleanLiteralInConditionAndUnless() throws Exception {
        Method badCondition = SampleBean.class.getMethod("staticBadCondition", String.class);
        Method badUnless = SampleBean.class.getMethod("staticBadUnless", String.class);
        Method validMethod = SampleBean.class.getMethod("validBoolean", String.class);

        assertThatThrownBy(() -> evaluator.validate(metadataResolver.resolveCacheable(badCondition)))
            .isInstanceOf(CacheConfigurationException.class)
            .hasMessageContaining("Boolean");

        assertThatThrownBy(() -> evaluator.validate(metadataResolver.resolveCacheable(badUnless)))
            .isInstanceOf(CacheConfigurationException.class)
            .hasMessageContaining("Boolean");

        evaluator.validate(metadataResolver.resolveCacheable(validMethod));
    }

    @Test
    void shouldThrowCacheConfigurationExceptionWhenRuntimeConditionOrUnlessEvaluatesToNonBoolean() throws Exception {
        Method runtimeBadCondition = SampleBean.class.getMethod("runtimeBadCondition", String.class);
        CacheOperationDescriptor conditionDesc = metadataResolver.resolveCacheable(runtimeBadCondition);
        assertThatThrownBy(() -> evaluator.resolve(conditionDesc, runtimeBadCondition, new Object[] { "u-1" }, null))
            .isInstanceOf(CacheConfigurationException.class)
            .hasMessageContaining("condition");

        assertThatThrownBy(() -> evaluator.evaluateCondition(conditionDesc, runtimeBadCondition, new Object[] { null }))
            .isInstanceOf(CacheConfigurationException.class)
            .hasMessageContaining("condition");

        Method runtimeBadUnless = SampleBean.class.getMethod("runtimeBadUnless", String.class);
        CacheOperationDescriptor unlessDesc = metadataResolver.resolveCacheable(runtimeBadUnless);
        ResolvedCacheOperation resolved = evaluator.resolve(unlessDesc, runtimeBadUnless, new Object[] { "u-1" }, null);
        assertThatThrownBy(() -> evaluator.shouldWriteToCache(resolved, runtimeBadUnless, new Object[] { "u-1" }, "ok"))
            .isInstanceOf(CacheConfigurationException.class)
            .hasMessageContaining("unless");

        Method validMethod = SampleBean.class.getMethod("validBoolean", String.class);
        CacheOperationDescriptor validDesc = metadataResolver.resolveCacheable(validMethod);
        ResolvedCacheOperation validResolved = evaluator.resolve(validDesc, validMethod, new Object[] { "u-1" }, null);
        assertThat(validResolved.conditionMatched()).isTrue();
        assertThat(evaluator.shouldWriteToCache(validResolved, validMethod, new Object[] { "u-1" }, "ok")).isTrue();
        assertThat(evaluator.shouldWriteToCache(validResolved, validMethod, new Object[] { "u-1" }, null)).isFalse();
    }

    @QuickCacheConfig(cacheName = "spel-test")
    static class SampleBean {

        @QuickCacheable(key = "#id", condition = "'yes'")
        public String staticBadCondition(String id) {
            return id;
        }

        @QuickCacheable(key = "#id", unless = "123")
        public String staticBadUnless(String id) {
            return id;
        }

        @QuickCacheable(key = "#id", condition = "#id")
        public String runtimeBadCondition(String id) {
            return id;
        }

        @QuickCacheable(key = "#id", unless = "#result")
        public String runtimeBadUnless(String id) {
            return id;
        }

        @QuickCacheable(key = "#id", condition = "#id != null", unless = "#result == null")
        public String validBoolean(String id) {
            return id;
        }

    }

}
