package org.dw.cache.spi.impl;

import org.dw.cache.spi.CacheRateLimiter;

import io.github.resilience4j.ratelimiter.RateLimiter;

public class Resilience4jRateLimiterAdapter implements CacheRateLimiter {

    private final RateLimiter rateLimiter;

    public Resilience4jRateLimiterAdapter(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean allow(String resource) {
        // 必须严格按 Resilience4j 2.3.x 语义执行；若不可用视为配置/版本错误
        try {
            return rateLimiter.acquirePermission();
        } catch (NoSuchMethodError e) {
            throw new IllegalStateException("Resilience4j RateLimiter API incompatible: tryAcquirePermission() not found", e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Resilience4j RateLimiter permission check failed", e);
        }
    }
}

