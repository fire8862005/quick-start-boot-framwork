package org.dw.cache.spi.impl;

import org.dw.cache.spi.CacheRateLimiter;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Resilience4jRateLimiterAdapter implements CacheRateLimiter {

    private final RateLimiterRegistry rateLimiterRegistry;

    public Resilience4jRateLimiterAdapter(RateLimiterRegistry rateLimiterRegistry) {
        this.rateLimiterRegistry = rateLimiterRegistry;
    }

    @Override
    public boolean allow(String resource) {
        //这里可以根据resource定制不同的resilience4jconfig（可以在用户侧的yaml文件中定义 default 配置 + baseConfig 继承）
        // 来达到为不同类型的resource定制不同的限流配置
        RateLimiter limiter = rateLimiterRegistry.rateLimiter(resource); // 根据资源名称获取限流器
        try {
            return limiter.acquirePermission();
        } catch (Exception e) {
            log.warn("RateLimiter check failed for resource: {}, error: {}", resource, e.toString());
            return true; // “fail-open”
        }
    }
}

