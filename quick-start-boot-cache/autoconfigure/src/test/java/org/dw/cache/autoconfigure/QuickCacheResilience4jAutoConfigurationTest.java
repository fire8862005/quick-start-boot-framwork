package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

import org.dw.cache.autoconfigure.support.Resilience4jCacheGuard;
import org.dw.cache.core.guard.CacheGuard;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * B1 回归测试：存在 Resilience4j Registry 时默认装配 Resilience4jCacheGuard。
 */
class QuickCacheResilience4jAutoConfigurationTest {

    @Test
    void shouldPreferResilience4jCacheGuardOverNoopWhenRegistriesPresent() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.all())
            .withBean(RateLimiterRegistry.class, RateLimiterRegistry::ofDefaults)
            .withBean(CircuitBreakerRegistry.class, CircuitBreakerRegistry::ofDefaults)
            .run(context -> {
                assertThat(context).hasSingleBean(CacheGuard.class);
                assertThat(context.getBean(CacheGuard.class)).isInstanceOf(Resilience4jCacheGuard.class);
            });
    }

}
