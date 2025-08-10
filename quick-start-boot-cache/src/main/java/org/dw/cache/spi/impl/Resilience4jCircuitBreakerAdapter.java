package org.dw.cache.spi.impl;

import java.util.concurrent.TimeUnit;

import org.dw.cache.spi.CacheCircuitBreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;

public class Resilience4jCircuitBreakerAdapter implements CacheCircuitBreaker {

    private final CircuitBreaker circuitBreaker;

    public Resilience4jCircuitBreakerAdapter(CircuitBreaker circuitBreaker) {
        this.circuitBreaker = circuitBreaker;
    }

    /**
     * 尝试获取访问资源的权限。
     *
     * @param resource 要访问的资源名称（此处未使用）
     * @return 如果允许访问返回 true，否则返回 false
     */
    @Override
    public boolean allow(String resource) {
        return circuitBreaker.tryAcquirePermission();
    }

    // 2.3.0 风格：由 AOP 传入真实时长

    @Override
    public void onSuccess(String resource, long duration, TimeUnit unit) {
        circuitBreaker.onSuccess(duration, unit);
    }

    @Override
    public void onError(String resource, long duration, TimeUnit unit, Throwable t) {
        circuitBreaker.onError(duration, unit, t);
    }
}

