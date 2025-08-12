package org.dw.cache.autoconfigure;

import org.dw.cache.aop.CacheAspect;
import org.dw.cache.aop.SpelEvaluator;
import org.dw.cache.config.CacheRefreshProperties;
import org.dw.cache.core.CacheFacade;
import org.dw.cache.refresh.BackgroundRefreshExecutor;
import org.dw.cache.spi.CacheCircuitBreaker;
import org.dw.cache.spi.CacheKeyGenerator;
import org.dw.cache.spi.CacheRateLimiter;
import org.dw.cache.spi.CacheVersionStrategy;
import org.dw.cache.spi.impl.NoopCircuitBreaker;
import org.dw.cache.spi.impl.NoopRateLimiter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class CacheAopAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SpelEvaluator cacheSpelEvaluator() {
        return new SpelEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheAspect cacheAspect(CacheFacade cacheFacade, CacheKeyGenerator keyGenerator,
                                   SpelEvaluator spelEvaluator,
                                   CacheVersionStrategy timestampVersionStrategy,
                                   CacheVersionStrategy incrementVersionStrategy,
                                   CacheRateLimiter rateLimiter,
                                   CacheCircuitBreaker circuitBreaker,
                                   BackgroundRefreshExecutor backgroundRefreshExecutor,
                                   CacheRefreshProperties refreshProperties) {
        return new CacheAspect(cacheFacade,keyGenerator, spelEvaluator, timestampVersionStrategy, incrementVersionStrategy,
                rateLimiter, circuitBreaker, backgroundRefreshExecutor, refreshProperties);
    }

    // 如果未引入了 Resilience4j默认 Noop 实现
    @Bean
    @ConditionalOnMissingBean(CacheRateLimiter.class)
    public CacheRateLimiter noopRateLimiter() {
        return new NoopRateLimiter();
    }

    @Bean
    @ConditionalOnMissingBean(CacheCircuitBreaker.class)
    public CacheCircuitBreaker noopCircuitBreaker() {
        return new NoopCircuitBreaker();
    }
}