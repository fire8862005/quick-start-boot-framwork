package org.dw.cache.autoconfigure;

import org.dw.cache.spi.CacheCircuitBreaker;
import org.dw.cache.spi.CacheRateLimiter;
import org.dw.cache.spi.impl.Resilience4jCircuitBreakerAdapter;
import org.dw.cache.spi.impl.Resilience4jRateLimiterAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

@ConditionalOnClass({RateLimiter.class, RateLimiterRegistry.class})
public class Resilience4jIntegrationConfiguration {

    @Bean
    @ConditionalOnMissingBean(CacheRateLimiter.class)
    public CacheRateLimiter resilience4jRateLimiter(RateLimiterRegistry rateLimiterRegistry) {
        RateLimiter limiter = rateLimiterRegistry.rateLimiter("cache-default");
        return new Resilience4jRateLimiterAdapter(limiter);
    }

    @Bean
    @ConditionalOnMissingBean(CacheCircuitBreaker.class)
    public CacheCircuitBreaker resilience4jCircuitBreaker(CircuitBreakerRegistry circuitBreakerRegistry) {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("cache-default");
        return new Resilience4jCircuitBreakerAdapter(cb);
    }
}