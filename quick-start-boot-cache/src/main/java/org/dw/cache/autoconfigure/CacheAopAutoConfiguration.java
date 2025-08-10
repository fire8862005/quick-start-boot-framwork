package org.dw.cache.autoconfigure;

import org.dw.cache.aop.CacheAspect;
import org.dw.cache.aop.SpelEvaluator;
import org.dw.cache.config.CacheRefreshProperties;
import org.dw.cache.core.CacheFacade;
import org.dw.cache.refresh.BackgroundRefreshExecutor;
import org.dw.cache.spi.CacheCircuitBreaker;
import org.dw.cache.spi.CacheRateLimiter;
import org.dw.cache.spi.CacheVersionStrategy;
import org.dw.cache.spi.impl.NoopCircuitBreaker;
import org.dw.cache.spi.impl.NoopRateLimiter;
import org.dw.cache.spi.impl.Resilience4jCircuitBreakerAdapter;
import org.dw.cache.spi.impl.Resilience4jRateLimiterAdapter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.context.annotation.Bean;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

@AutoConfiguration
public class CacheAopAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SpelEvaluator cacheSpelEvaluator() {
        return new SpelEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheAspect cacheAspect(CacheFacade cacheFacade, SpelEvaluator spelEvaluator,
                                   CacheVersionStrategy timestampVersionStrategy,
                                   CacheVersionStrategy incrementVersionStrategy,
                                   CacheRateLimiter rateLimiter,
                                   CacheCircuitBreaker circuitBreaker,
                                   BackgroundRefreshExecutor backgroundRefreshExecutor,
                                   CacheRefreshProperties refreshProperties) {
        return new CacheAspect(cacheFacade, spelEvaluator, timestampVersionStrategy, incrementVersionStrategy,
                rateLimiter, circuitBreaker, backgroundRefreshExecutor, refreshProperties);
    }

    // 默认 Noop 实现
    @Bean
    @ConditionalOnMissingClass("io.github.resilience4j.ratelimiter.RateLimiter")
    @ConditionalOnMissingBean(CacheRateLimiter.class)
    public CacheRateLimiter noopRateLimiter() {
        return new NoopRateLimiter();
    }

    @Bean
    @ConditionalOnMissingClass("io.github.resilience4j.circuitbreaker.CircuitBreaker")
    @ConditionalOnMissingBean(CacheCircuitBreaker.class)
    public CacheCircuitBreaker noopCircuitBreaker() {
        return new NoopCircuitBreaker();
    }

    // 如果引入了 Resilience4j，则优先使用它的实现
    @Bean
    @ConditionalOnClass(RateLimiter.class)
    @ConditionalOnMissingBean(CacheRateLimiter.class)
    public CacheRateLimiter resilience4jRateLimiter(RateLimiterRegistry rateLimiterRegistry) {
        RateLimiter limiter = rateLimiterRegistry.rateLimiter("cache-default");
        return new Resilience4jRateLimiterAdapter(limiter);
    }

    @Bean
    @ConditionalOnClass(CircuitBreaker.class)
    @ConditionalOnMissingBean(CacheCircuitBreaker.class)
    public CacheCircuitBreaker resilience4jCircuitBreaker(CircuitBreakerRegistry circuitBreakerRegistry) {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("cache-default");
        return new Resilience4jCircuitBreakerAdapter(cb);
    }
}