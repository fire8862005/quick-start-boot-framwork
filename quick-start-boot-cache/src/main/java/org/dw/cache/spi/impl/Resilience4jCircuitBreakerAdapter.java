package org.dw.cache.spi.impl;

import java.util.concurrent.TimeUnit;

import org.dw.cache.spi.CacheCircuitBreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Resilience4jCircuitBreakerAdapter implements CacheCircuitBreaker {

    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public Resilience4jCircuitBreakerAdapter(CircuitBreakerRegistry circuitBreakerRegistry) {
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    /**
     * 尝试获取访问资源的权限。
     *
     * @param resource 要访问的资源名称（此处未使用）
     * @return 如果允许访问返回 true，否则返回 false
     */
    @Override
    public boolean allow(String resource) {
        //这里可以根据resource定制不同的resilience4jconfig（可以在用户侧的yaml文件中定义 default 配置 + baseConfig 继承）
        // 来达到为不同类型的resource定制不同的熔断配置
        // 根据资源名称获取限流器
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(resource);
        try {
            return circuitBreaker.tryAcquirePermission();
        } catch (Exception e) {
            log.warn("CircuitBreaker check failed for resource: {}, error: {}", resource, e.toString());
            return true; // “fail-open”
        }
    }

    @Override
    public void onSuccess(String resource, long duration, TimeUnit unit) {
        try {
            // 根据资源名称获取限流器
            CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(resource);
            circuitBreaker.onSuccess(duration, unit);
        } catch (Exception e) {
            log.warn("circuitBreaker process onSuccess failed for resource: {}, error: {}", resource, e.toString());
        }
    }

    @Override
    public void onError(String resource, long duration, TimeUnit unit, Throwable t) {
        try {
            // 根据资源名称获取熔断器
            CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(resource);
            circuitBreaker.onError(duration, unit, t);
        } catch (Exception e) {
            log.warn("circuitBreaker process onError failed for resource: {}, error: {}", resource, e.toString());
        }
    }
}

