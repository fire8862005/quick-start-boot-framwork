package org.dw.cache.autoconfigure.support;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

import org.dw.cache.api.exception.CachePolicyViolationException;
import org.dw.cache.core.guard.CacheGuard;

/**
 * 基于 Resilience4j 的缓存准入保护器。
 */
public class Resilience4jCacheGuard implements CacheGuard {

    private final RateLimiterRegistry rateLimiterRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final boolean strictMode;

    public Resilience4jCacheGuard(RateLimiterRegistry rateLimiterRegistry,
                                  CircuitBreakerRegistry circuitBreakerRegistry,
                                  boolean strictMode) {
        this.rateLimiterRegistry = rateLimiterRegistry;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.strictMode = strictMode;
    }

    @Override
    public boolean allow(String resourceName) {
        try {
            RateLimiter rateLimiter = rateLimiterRegistry == null ? null : rateLimiterRegistry.rateLimiter(resourceName);
            if (rateLimiter != null && !rateLimiter.acquirePermission()) {
                return false;
            }
            CircuitBreaker circuitBreaker = circuitBreakerRegistry == null ? null : circuitBreakerRegistry.circuitBreaker(resourceName);
            return circuitBreaker == null || circuitBreaker.tryAcquirePermission();
        } catch (RuntimeException runtimeException) {
            if (strictMode) {
                throw new CachePolicyViolationException("Resilience4j 准入检查失败",
                        runtimeException,
                        Map.of("resourceName", resourceName));
            }
            return true;
        }
    }

    @Override
    public void onSuccess(String resourceName) {
        if (circuitBreakerRegistry == null) {
            return;
        }
        try {
            circuitBreakerRegistry.circuitBreaker(resourceName).onSuccess(0, TimeUnit.NANOSECONDS);
        } catch (RuntimeException runtimeException) {
            if (strictMode) {
                throw new CachePolicyViolationException("Resilience4j 成功回调失败",
                        runtimeException,
                        Map.of("resourceName", resourceName));
            }
        }
    }

    @Override
    public void onFailure(String resourceName, Throwable failure) {
        if (circuitBreakerRegistry == null) {
            return;
        }
        try {
            circuitBreakerRegistry.circuitBreaker(resourceName).onError(0, TimeUnit.NANOSECONDS, failure);
        } catch (RuntimeException runtimeException) {
            if (strictMode) {
                throw new CachePolicyViolationException("Resilience4j 失败回调失败",
                        runtimeException,
                        Map.of("resourceName", resourceName));
            }
        }
    }
}
