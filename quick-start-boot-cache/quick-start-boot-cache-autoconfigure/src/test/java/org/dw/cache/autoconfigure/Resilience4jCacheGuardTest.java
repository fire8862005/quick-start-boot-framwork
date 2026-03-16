package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

import org.dw.cache.api.exception.CachePolicyViolationException;
import org.dw.cache.autoconfigure.support.Resilience4jCacheGuard;
import org.junit.jupiter.api.Test;

class Resilience4jCacheGuardTest {

    @Test
    void shouldFailOpenWhenStrictModeDisabled() {
        RateLimiterRegistry rateLimiterRegistry = mock(RateLimiterRegistry.class);
        when(rateLimiterRegistry.rateLimiter("user#find")).thenThrow(new IllegalStateException("boom"));

        Resilience4jCacheGuard cacheGuard = new Resilience4jCacheGuard(rateLimiterRegistry, null, false);

        assertThat(cacheGuard.allow("user#find")).isTrue();
    }

    @Test
    void shouldFailFastWhenStrictModeEnabled() {
        CircuitBreakerRegistry circuitBreakerRegistry = mock(CircuitBreakerRegistry.class);
        when(circuitBreakerRegistry.circuitBreaker("user#find")).thenThrow(new IllegalStateException("boom"));

        Resilience4jCacheGuard cacheGuard = new Resilience4jCacheGuard(null, circuitBreakerRegistry, true);

        assertThatThrownBy(() -> cacheGuard.onSuccess("user#find"))
                .isInstanceOf(CachePolicyViolationException.class)
                .hasMessageContaining("Resilience4j 成功回调失败");
    }
}
